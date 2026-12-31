package com.saymuc.spotifymod.report;

import java.util.*;

/** A bounded session-local log of allowlisted diagnostic events. Never stores raw messages or arguments. */
public final class ReportDiagnostics {
    private static final Deque<ReportPayload.Diagnostic> events=new ArrayDeque<>();
    private static boolean pending;
    private static long lastNotice;
    private ReportDiagnostics(){}
    /** Keep evidence of work in progress without announcing a failure to the player. */
    public static synchronized void recordAttempt(ReportPayload.Event event){
        recordQuiet(event,null);
    }
    /** Non-terminal, expected or already surfaced failures remain available in reports. */
    public static synchronized void recordQuiet(ReportPayload.Event event,Throwable error){
        append(event,error,false);
    }
    public static synchronized void record(ReportPayload.Event event,Throwable error){
        append(event,error,true);
    }
    private static void append(ReportPayload.Event event,Throwable error,boolean notify){
        if(event==null)return;
        String type=error==null?"":error.getClass().getName();
        List<String> frames=new ArrayList<>();
        if(error!=null)for(StackTraceElement frame:error.getStackTrace()){
            if(frames.size()>=4)break;
            if(frame.getClassName().startsWith("com.saymuc.spotifymod."))
                frames.add(frame.getClassName()+"#"+frame.getMethodName()+":"+Math.max(0,frame.getLineNumber()));
        }
        if(events.size()==ReportPayload.MAX_EVENTS)events.removeFirst();
        events.addLast(new ReportPayload.Diagnostic(System.currentTimeMillis(),event.name(),type,List.copyOf(frames)));
        if(notify)pending=true;
    }
    public static synchronized List<ReportPayload.Diagnostic> snapshot(){return List.copyOf(events);}
    public static synchronized boolean pollNotice(long now){
        if(!pending)return false;
        pending=false;
        if(lastNotice!=0&&now-lastNotice<60_000_000_000L)return false;
        lastNotice=now;return true;
    }
}
