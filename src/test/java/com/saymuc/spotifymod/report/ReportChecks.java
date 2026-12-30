package com.saymuc.spotifymod.report;

import java.util.*;

public final class ReportChecks {
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args){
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
        for(int n=0;n<40;n++)ReportDiagnostics.record(ReportPayload.Event.CONFIG,new IllegalStateException("not to be sent"));
        check(ReportDiagnostics.snapshot().size()==16,"bounded ring");
        check(!ReportDiagnostics.snapshot().toString().contains("not to be sent"),"no exception messages");
        check(ReportDiagnostics.pollNotice(1),"first notice");
        ReportDiagnostics.record(ReportPayload.Event.PLAYBACK,null);
        check(!ReportDiagnostics.pollNotice(2),"throttled notice");
        check(ReportDiagnostics.pollNotice(60_000_000_002L),"later notice");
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
        System.out.println("PASS: report privacy, bounded logs, notification and abuse limits");
    }
}
