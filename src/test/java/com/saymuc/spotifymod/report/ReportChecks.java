package com.saymuc.spotifymod.report;

import java.util.*;

public final class ReportChecks {
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        String privateText="token: fixture-secret https://example.invalid/private user@example.invalid 192.0.2.1 C:\\Users\\test\\private.txt";
        var diagnostic=new ReportPayload.Diagnostic(1000,"PLAYBACK","java.lang.IllegalStateException",
            List.of("com.saymuc.spotifymod.client.SpotifyService#submit:12","/home/private","com.invalid.Secret#x:1"));
        var report=new ReportPayload(1,"Fixture","PREMIUM","FABRIC_1.21.11","0.1.0","Falha "+privateText,List.of(diagnostic)).normalized();
        check(report.description().startsWith("Falha"),"relato preservado");
        for(String secret:List.of("fixture-secret","example.invalid","192.0.2.1","Users","private.txt"))
            check(!report.description().contains(secret),"redaction "+secret);
        check(report.diagnostics().get(0).frames().size()==1,"frames allowlisted");
        check(report.diagnosticsText().contains("PLAYBACK")&&!report.diagnosticsText().contains("private"),"structured log");
        String unicode="🎵".repeat(700);check(ReportPayload.cleanDescription(unicode).codePointCount(0,ReportPayload.cleanDescription(unicode).length())==700,"Unicode size");
        ReportDiagnostics.recordAttempt(ReportPayload.Event.LOGIN);
        check(ReportDiagnostics.snapshot().size()==1&&ReportDiagnostics.snapshot().get(0).event().equals("LOGIN"),"in-flight login in report");
        check(!ReportDiagnostics.pollNotice(1),"attempt alone is not an error notification");
        ReportDiagnostics.recordQuiet(ReportPayload.Event.LOOKUP,new java.io.IOException("background"));
        check(ReportDiagnostics.snapshot().size()==2&&!ReportDiagnostics.pollNotice(2),"background failure retained silently");
        for(int n=0;n<40;n++)ReportDiagnostics.record(ReportPayload.Event.CONFIG,new IllegalStateException("not to be sent"));
        check(ReportDiagnostics.snapshot().size()==16,"bounded ring");
        check(!ReportDiagnostics.snapshot().toString().contains("not to be sent"),"no exception messages");
        check(ReportDiagnostics.pollNotice(1),"first notice");
        ReportDiagnostics.record(ReportPayload.Event.PLAYBACK,null);
        check(!ReportDiagnostics.pollNotice(2),"throttled notice");
        check(!ReportDiagnostics.pollNotice(60_000_000_002L),"suppressed error never appears later");
        ReportDiagnostics.record(ReportPayload.Event.PLAYBACK,new IllegalStateException("terminal"));
        check(ReportDiagnostics.pollNotice(60_000_000_003L),"new terminal failure notified");
        String bodyHash=ReportProof.hash("fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String ticket="90000."+"a".repeat(32)+"."+bodyHash+"."+"b".repeat(64);
        String proof=ReportProof.solve(ticket);
        check(ReportProof.verify(ticket,proof),"proof verifies");
        check(!ReportProof.verify(ticket,"invalid"),"invalid proof rejected");
        check(!ReportProof.verify("invalid",proof),"invalid ticket rejected");
        ReportSendGate sendGate=new ReportSendGate();
        check(sendGate.begin(0)==0,"initial admission");
        check(sendGate.begin(31_000_000_000L)==-1,"one in-flight even after cooldown");
        sendGate.finish();
        check(sendGate.begin(1)==30,"cooldown rounds up");
        check(sendGate.begin(29_000_000_001L)==1,"one second remains");
        check(sendGate.begin(30_000_000_000L)==0,"30-second interval");
        sendGate.finish();
        ReportRateGate gate=new ReportRateGate();
        check(gate.allow("source-a",1000),"first source allowance");
        check(!gate.allow("source-a",30999),"server cooldown");
        check(gate.allow("source-a",31000),"server interval elapsed");
        check(gate.allow("source-a",61000),"third source allowance");
        check(!gate.allow("source-a",91000),"source blocked");
        for(int n=0;n<9;n++)check(gate.allow("source-"+n,91000),"global allowance");
        check(!gate.allow("other",91000),"global burst cap");
        check(gate.allow("source-a",601000),"window expiry");
        var dir=java.nio.file.Files.createTempDirectory("spotify-report-log");
        try{
            var logs=java.nio.file.Files.createDirectory(dir.resolve("logs"));var file=logs.resolve("latest.log");
            String log="[14:20:30] [Render thread/ERROR]: Spotify playback failed: Connection reset\n"
                +"java.io.IOException: Connection reset\n  at com.saymuc.spotifymod.client.SpotifyService.play(SpotifyService.java:42)\n"
                +"[CHAT] fixture private chat\naccess_token=fixture-private-token\n"
                +"Server 192.0.2.1 URL https://example.invalid/key and username user@example.invalid\n"
                +"[14:20:31] [INFO]: file C:\\Users\\Secret User\\config.json\n";
            java.nio.file.Files.writeString(file,"old data\n".repeat(30000)+log);
            String filtered=ReportLog.read(dir);
            check(filtered.contains("Connection reset")&&filtered.contains("SpotifyService.java:42")&&filtered.contains("[14:20:30]"),"real diagnostics retained");
            for(String secret:List.of("fixture private chat","fixture-private-token","example.invalid","192.0.2.1","Secret User","old data".repeat(2)))
                check(!filtered.contains(secret),"private log redaction "+secret);
            check(filtered.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=ReportLog.MAX_LOG_BYTES,"log byte cap");
            check(filtered.lines().count()<=ReportLog.MAX_LINES,"log line cap");
            check(ReportLog.sanitize(filtered).equals(filtered),"server re-normalization preserves reviewed snapshot");
            var extended=new ReportPayload(1,"Fixture","PREMIUM","FABRIC_1.21.11","0.1.1","Falha",List.of(),log).normalized();
            check(extended.latestLog().contains("Connection reset")&&!extended.latestLog().contains("fixture-private-token"),"payload sanitizes independently");
            check(report.latestLog().isEmpty(),"old reports still accepted");
            java.nio.file.Files.delete(file);
            check(ReportLog.read(dir).isEmpty(),"missing file handled");
            try{
                var outside=java.nio.file.Files.writeString(dir.resolve("private.txt"),"secret outside log");
                java.nio.file.Files.createSymbolicLink(file,outside);
                check(ReportLog.read(dir).isEmpty(),"symlink rejected");
            }catch(UnsupportedOperationException|java.io.IOException ignored){}
        }finally{try(var paths=java.nio.file.Files.walk(dir)){for(var path:paths.sorted(java.util.Comparator.reverseOrder()).toList())java.nio.file.Files.deleteIfExists(path);}}
        System.out.println("PASS: report privacy, bounded logs, notification and abuse limits");
    }
}
