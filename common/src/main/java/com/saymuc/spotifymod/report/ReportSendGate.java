package com.saymuc.spotifymod.report;

import java.util.concurrent.TimeUnit;

/** Monotonic client cooldown. Never schedules or retries a report. */
public final class ReportSendGate {
    public static final long COOLDOWN_MS=30_000L;
    private static final long COOLDOWN_NANOS=TimeUnit.MILLISECONDS.toNanos(COOLDOWN_MS);
    private boolean inFlight,attempted;
    private long lastAttempt;
    /** 0 = admitted; -1 = operation in progress; positive = seconds until next attempt. */
    public synchronized long begin(long now){
        if(inFlight)return -1;
        if(attempted){
            long remaining=COOLDOWN_NANOS-(now-lastAttempt);
            if(remaining>0)return (remaining+999_999_999L)/1_000_000_000L;
        }
        attempted=true;lastAttempt=now;inFlight=true;return 0;
    }
    public synchronized void finish(){inFlight=false;}
}
