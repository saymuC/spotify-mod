package com.saymuc.spotifymod.party;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.saymuc.spotifymod.report.ReportPayload;
import com.saymuc.spotifymod.report.ReportRateGate;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Semaphore;
import java.util.function.LongSupplier;

/** Public report ingress; independent from room identities/protocol. No request bodies or addresses logged. */
final class ReportEndpoint {
    interface Sink { boolean send(ReportPayload report) throws IOException; }
    private final Sink sink;
    private final LongSupplier clock;
    private final ReportRateGate gate=new ReportRateGate();
    private final Semaphore delivery=new Semaphore(1);
    private static final Gson GSON=new Gson();
    ReportEndpoint(Sink sink,LongSupplier clock){this.sink=sink;this.clock=clock;}
    void handle(HttpExchange x){
        try(x){
            if(!x.getRequestURI().getRawPath().equals("/v1/report")||x.getRequestURI().getRawQuery()!=null||!"POST".equals(x.getRequestMethod())){reply(x,405);return;}
            if(sink==null){reply(x,503);return;}
            String content=x.getRequestHeaders().getFirst("Content-Type");
            if(content==null||!content.split(";",2)[0].trim().equalsIgnoreCase("application/json")){reply(x,415);return;}
            int size;
            try{size=Integer.parseInt(x.getRequestHeaders().getFirst("Content-Length"));}catch(RuntimeException e){reply(x,411);return;}
            if(size<=0||size>ReportPayload.MAX_BYTES){reply(x,413);return;}
            if(!delivery.tryAcquire()){reply(x,429);return;}
            try{
                // Do not trust X-Forwarded-For from public clients. A proxy may share this budget.
                String source=x.getRemoteAddress().getAddress().getHostAddress();
                if(!gate.allow(source,clock.getAsLong())){reply(x,429);return;}
                byte[] bytes=x.getRequestBody().readNBytes(size+1);
                if(bytes.length!=size){reply(x,400);return;}
                ReportPayload safe;
                try{
                    var json=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8));
                    if(!json.isJsonObject()){reply(x,400);return;}
                    var raw=GSON.fromJson(json,ReportPayload.class);
                    if(raw==null){reply(x,400);return;}
                    safe=raw.normalized();
                }catch(RuntimeException|StackOverflowError e){reply(x,400);return;}
                boolean sent;
                try{sent=sink.send(safe);}catch(IOException|RuntimeException e){sent=false;}
                // No retry: avoid duplicate deliveries or accidental spam after an ambiguous timeout.
                reply(x,sent?204:502);
            }finally{delivery.release();}
        }catch(IOException|RuntimeException ignored){}
    }
    private static void reply(HttpExchange x,int code)throws IOException{
        x.getResponseHeaders().set("Cache-Control","no-store");
        x.sendResponseHeaders(code,-1);
    }
}
