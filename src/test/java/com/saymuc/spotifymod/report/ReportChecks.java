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
        ReportRateGate gate=new ReportRateGate();
        for(int n=0;n<3;n++)check(gate.allow("source-a",1000),"per source allowance");
        check(!gate.allow("source-a",1000),"source blocked");
        for(int n=0;n<9;n++)check(gate.allow("source-"+n,1000),"global allowance");
        check(!gate.allow("other",1000),"global burst cap");
        check(gate.allow("source-a",601000),"window expiry");
        System.out.println("PASS: report privacy, bounded logs, notification and abuse limits");
    }
}
