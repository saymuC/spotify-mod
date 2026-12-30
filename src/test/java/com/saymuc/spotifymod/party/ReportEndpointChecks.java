package com.saymuc.spotifymod.party;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.saymuc.spotifymod.report.ReportPayload;
import com.saymuc.spotifymod.report.ReportProof;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.*;

public final class ReportEndpointChecks {
    private static final Gson GSON=new Gson();
    private static final HttpClient HTTP=HttpClient.newHttpClient();
    private record Admission(String digest,String ticket,String proof){}
    private static void eq(Object expected,Object actual){if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);}
    private static HttpRequest.Builder request(int port,String path){
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(8));
    }
    private static Admission ticket(int port,String body)throws Exception{
        String digest=ReportProof.hash(body.getBytes(StandardCharsets.UTF_8));
        var res=HTTP.send(request(port,"/v1/report/challenge").header(ReportProof.DIGEST,digest).GET().build(),HttpResponse.BodyHandlers.ofString());
        eq(200,res.statusCode());
        return new Admission(digest,res.body(),ReportProof.solve(res.body()));
    }
    private static int post(int port,String path,String type,String body,Admission a)throws Exception{
        var req=request(port,path).header("Content-Type",type);
        if(a!=null)req.header(ReportProof.DIGEST,a.digest()).header(ReportProof.TICKET,a.ticket()).header(ReportProof.PROOF,a.proof());
        return HTTP.send(req.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.discarding()).statusCode();
    }
    private static int send(int port,String body,Admission a)throws Exception{return post(port,"/v1/report","application/json",body,a);}
    private static int send(int port,String body)throws Exception{return send(port,body,ticket(port,body));}
    private static Socket incomplete(int port,String body,Admission a)throws Exception{
        var socket=new Socket("127.0.0.1",port);
        socket.setSoTimeout(8500);
        String headers="POST /v1/report HTTP/1.1\r\nHost: localhost\r\nContent-Type: application/json\r\nContent-Length: "
            +body.getBytes(StandardCharsets.UTF_8).length+"\r\n"+ReportProof.DIGEST+": "+a.digest()+"\r\n"+ReportProof.TICKET+": "+a.ticket()+"\r\n"
            +ReportProof.PROOF+": "+a.proof()+"\r\n\r\n";
        socket.getOutputStream().write((headers+"{").getBytes(StandardCharsets.US_ASCII));socket.getOutputStream().flush();
        return socket;
    }
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("report-test");
        try{run(dir);}finally{try(var files=Files.walk(dir)){for(Path p:files.sorted(java.util.Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
    static void run(Path dir)throws Exception{
        AtomicLong clock=new AtomicLong(1000);
        AtomicInteger deliveries=new AtomicInteger();
        AtomicReference<ReportPayload> captured=new AtomicReference<>();
        ReportPayload input=new ReportPayload(1,"Fixture","PREMIUM","FABRIC_1.21.11","0.1.0","Falha @everyone token: example-secret",
            List.of(new ReportPayload.Diagnostic(1000,"LOGIN","java.io.IOException",List.of("com.saymuc.spotifymod.client.SpotifyService#login:42"))),"[12:34:56] [ERROR]: Connection reset\naccess_token=secret-fixture\n");
        var oldJson=GSON.toJsonTree(input).getAsJsonObject();oldJson.remove("latestLog");
        var oldReport=GSON.fromJson(oldJson,ReportPayload.class).normalized();
        eq("",oldReport.latestLog());eq(1,JsonParser.parseString(DiscordReportSink.embed(oldReport)).getAsJsonObject().getAsJsonArray("attachments").size());
        String body=GSON.toJson(input);
        try(var relay=new RoomRelay(new InetSocketAddress("127.0.0.1",0),"",dir.resolve("bans.txt"),clock::get,true,report->{
            captured.set(report);return deliveries.incrementAndGet()!=2;
        })){
            relay.start();int port=relay.port();
            eq(405,post(port,"/v1/report?ignored=x","application/json",body,null));
            eq(415,post(port,"/v1/report","text/plain",body,null));
            eq(413,post(port,"/v1/report","application/json","x".repeat(ReportPayload.MAX_BYTES+1),null));
            eq(403,send(port,body,null));
            eq(400,send(port,"{}"));
            var admission=ticket(port,body);
            String changed=admission.ticket().substring(0,admission.ticket().length()-1)+(admission.ticket().endsWith("a")?"b":"a");
            eq(403,send(port,body,new Admission(admission.digest(),changed,admission.proof())));
            eq(403,send(port,body,new Admission(admission.digest(),admission.ticket(),"invalid")));
            eq(400,send(port,body+" ",admission));
            var expired=ticket(port,body);
            clock.addAndGet(ReportProof.TICKET_MS);
            eq(403,send(port,body,expired));
            var slow=ticket(port,body);
            var valid=ticket(port,body);
            // A valid proof and incomplete body must not monopolize the delivery permit.
            try(Socket socket=incomplete(port,body,slow)){
                Thread.sleep(200);
                eq(204,send(port,body,valid));eq(1,deliveries.get());
                eq(403,send(port,body,valid));eq(1,deliveries.get());
                eq(200,HTTP.send(request(port,"/healthz").GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode());
                // Server must terminate the incomplete request within the JDK deadline, not
                // wait for the client to close. Client's timeout is intentionally longer.
                eq(-1,socket.getInputStream().read());
            }
            eq("Falha @everyone [removido]",captured.get().description());
            var embed=JsonParser.parseString(DiscordReportSink.embed(captured.get())).getAsJsonObject();
            eq(0,embed.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").size());
            eq(1,embed.getAsJsonArray("embeds").size());
            eq(2,embed.getAsJsonArray("attachments").size());
            if(!captured.get().latestLog().contains("Connection reset")||captured.get().latestLog().contains("secret-fixture"))throw new AssertionError("log redaction");
            String multipart=new String(DiscordReportSink.multipart(captured.get(),"fixture-boundary"),StandardCharsets.UTF_8);
            if(!multipart.contains("filename=\"latest.log\"")||!multipart.contains("Connection reset")||multipart.contains("secret-fixture"))throw new AssertionError("log attachment missing or unfiltered");
            eq(429,send(port,body));eq(1,deliveries.get());
            clock.addAndGet(30_000);
            var failed=ticket(port,body);
            eq(502,send(port,body,failed));eq(2,deliveries.get());
            eq(403,send(port,body,failed));eq(2,deliveries.get());
            clock.addAndGet(30_000);
            eq(204,send(port,body));eq(3,deliveries.get());
            clock.addAndGet(30_000);
            eq(429,send(port,body));eq(3,deliveries.get());
            clock.addAndGet(600_000);
            eq(204,send(port,body));eq(4,deliveries.get());
        }
        try(var disabled=new RoomRelay(new InetSocketAddress("127.0.0.1",0),"",dir.resolve("disabled.txt"),clock::get,true)){
            disabled.start();eq(503,send(disabled.port(),body,null));
            eq(503,HTTP.send(request(disabled.port(),"/v1/report/challenge").header(ReportProof.DIGEST,ReportProof.hash(body.getBytes(StandardCharsets.UTF_8))).GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode());
        }
        if(DiscordReportSink.fromEnvironment("https://example.invalid/api/webhooks/123456789012345678/invalid")!=null)throw new AssertionError("invalid webhook accepted");
        System.out.println("PASS: report deadline, independent delivery permit, signed ticket, proof, replay, privacy and quotas (mock sink only)");
    }
}
