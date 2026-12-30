package com.saymuc.spotifymod.party;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.saymuc.spotifymod.report.ReportPayload;
import com.saymuc.spotifymod.report.ReportProof;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;
import java.util.function.LongSupplier;

/** Public report ingress with a signed, single-use body-bound admission ticket. */
final class ReportEndpoint {
    interface Sink { boolean send(ReportPayload report) throws IOException; }
    private final Sink sink;
    private final LongSupplier clock;
    private final ReportAdmission admission=new ReportAdmission();
    private final Semaphore reads=new Semaphore(2),delivery=new Semaphore(1);
    private static final Gson GSON=new Gson();
    ReportEndpoint(Sink sink,LongSupplier clock){this.sink=sink;this.clock=clock;}
    void handle(HttpExchange x){
        try(x){
            String path=x.getRequestURI().getRawPath();
            if(x.getRequestURI().getRawQuery()!=null){reply(x,405);return;}
            if(sink==null){reply(x,503);return;}
            if(path.equals("/v1/report/challenge")){
                challenge(x);return;
            }
            if(!path.equals("/v1/report")||!"POST".equals(x.getRequestMethod())){reply(x,405);return;}
            String content=x.getRequestHeaders().getFirst("Content-Type");
            if(content==null||!content.split(";",2)[0].trim().equalsIgnoreCase("application/json")){reply(x,415);return;}
            int size;
            try{size=Integer.parseInt(x.getRequestHeaders().getFirst("Content-Length"));}catch(RuntimeException e){reply(x,411);return;}
            if(size<=0||size>ReportPayload.MAX_BYTES){reply(x,413);return;}
            if(x.getRequestHeaders().containsKey("Transfer-Encoding")){reply(x,400);return;}
            String ticket=x.getRequestHeaders().getFirst(ReportProof.TICKET),digest=x.getRequestHeaders().getFirst(ReportProof.DIGEST),
                proof=x.getRequestHeaders().getFirst(ReportProof.PROOF);
            if(!admission.verify(ticket,digest,proof,clock.getAsLong())){reply(x,403);return;}
            // Limit incomplete body reads separately. The JDK inbound request deadline also
            // closes slow/incomplete connections, even when no bytes arrive.
            if(!reads.tryAcquire()){reply(x,429);return;}
            ReportPayload safe;
            try{
                byte[] bytes=x.getRequestBody().readNBytes(size);
                if(bytes.length!=size||!ReportProof.hash(bytes).equals(digest)){reply(x,400);return;}
                try{
                    var json=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8));
                    if(!json.isJsonObject()){reply(x,400);return;}
                    var raw=GSON.fromJson(json,ReportPayload.class);
                    if(raw==null){reply(x,400);return;}
                    safe=raw.normalized();
                }catch(RuntimeException|StackOverflowError e){reply(x,400);return;}
            }finally{reads.release();}
            // No delivery permit or delivery quota is held during untrusted body reads.
            if(!delivery.tryAcquire()){reply(x,429);return;}
            try{
                String source=x.getRemoteAddress().getAddress().getHostAddress();
                if(!admission.claim(ticket,source,clock.getAsLong())){reply(x,429);return;}
                boolean sent;
                try{sent=sink.send(safe);}catch(IOException|RuntimeException e){sent=false;}
                reply(x,sent?204:502);
            }finally{delivery.release();}
        }catch(IOException|RuntimeException ignored){}
    }
    private void challenge(HttpExchange x)throws IOException{
        String length=x.getRequestHeaders().getFirst("Content-Length");
        if(!"GET".equals(x.getRequestMethod())||x.getRequestHeaders().containsKey("Transfer-Encoding")||
                length!=null&&!length.equals("0")){reply(x,405);return;}
        String digest=x.getRequestHeaders().getFirst(ReportProof.DIGEST);
        if(!ReportProof.isHash(digest)){reply(x,400);return;}
        byte[] ticket=admission.issue(digest,clock.getAsLong()).getBytes(StandardCharsets.US_ASCII);
        x.getResponseHeaders().set("Content-Type","text/plain; charset=us-ascii");
        x.getResponseHeaders().set("Cache-Control","no-store");
        x.sendResponseHeaders(200,ticket.length);x.getResponseBody().write(ticket);
    }
    private static void reply(HttpExchange x,int code)throws IOException{
        x.getResponseHeaders().set("Cache-Control","no-store");
        x.getResponseHeaders().set("Connection","close");
        x.sendResponseHeaders(code,-1);
    }
}
