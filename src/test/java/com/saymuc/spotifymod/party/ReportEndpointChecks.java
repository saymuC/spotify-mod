package com.saymuc.spotifymod.party;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.saymuc.spotifymod.report.ReportPayload;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.*;

public final class ReportEndpointChecks {
    private static final Gson GSON=new Gson();
    private static void eq(Object expected,Object actual){if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);}
    private static int post(int port,String path,String type,String body)throws Exception{
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(4))
            .header("Content-Type",type).POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return HttpClient.newHttpClient().send(req,HttpResponse.BodyHandlers.discarding()).statusCode();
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
            List.of(new ReportPayload.Diagnostic(1000,"LOGIN","java.io.IOException",List.of("com.saymuc.spotifymod.client.SpotifyService#login:42"))));
        String body=GSON.toJson(input);
        try(var relay=new RoomRelay(new InetSocketAddress("127.0.0.1",0),"",dir.resolve("bans.txt"),clock::get,true,report->{
            captured.set(report);return deliveries.incrementAndGet()!=2;
        })){
            relay.start();
            eq(405,post(relay.port(),"/v1/report?ignored=x","application/json",body));
            eq(415,post(relay.port(),"/v1/report","text/plain",body));
            eq(413,post(relay.port(),"/v1/report","application/json","x".repeat(ReportPayload.MAX_BYTES+1)));
            eq(400,post(relay.port(),"/v1/report","application/json","{}"));
            eq(204,post(relay.port(),"/v1/report","application/json",body));eq(1,deliveries.get());
            eq("Falha @everyone [removido]",captured.get().description());
            var embed=JsonParser.parseString(DiscordReportSink.embed(captured.get())).getAsJsonObject();
            eq(0,embed.getAsJsonObject("allowed_mentions").getAsJsonArray("parse").size());
            eq(1,embed.getAsJsonArray("embeds").size());
            eq(502,post(relay.port(),"/v1/report","application/json",body));eq(2,deliveries.get());
            eq(429,post(relay.port(),"/v1/report","application/json",body));eq(2,deliveries.get());
            clock.addAndGet(600_000);
            eq(204,post(relay.port(),"/v1/report","application/json",body));eq(3,deliveries.get());
            var health=HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+relay.port()+"/healthz")).GET().build(),HttpResponse.BodyHandlers.discarding());
            eq(200,health.statusCode());
        }
        try(var disabled=new RoomRelay(new InetSocketAddress("127.0.0.1",0),"",dir.resolve("disabled.txt"),clock::get,true)){
            disabled.start();eq(503,post(disabled.port(),"/v1/report","application/json",body));
        }
        if(DiscordReportSink.fromEnvironment("https://example.invalid/api/webhooks/123456789012345678/invalid")!=null)throw new AssertionError("invalid webhook accepted");
        System.out.println("PASS: report HTTP validation, redaction, styled embed, disabled mode and rate limits (mock sink only)");
    }
}
