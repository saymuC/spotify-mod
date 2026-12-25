package com.saymuc.spotifymod.client;

/**
 * One native reconnect grace period per outage, then at most four serialized stored-session
 * attempts (immediate, +10s, +30s, +60s). The budget resets only after a successful connection
 * or explicit cancellation. All times are monotonic; no sleeping or network calls on the tick.
 */
final class TransportWatchdog {
    static final long TIMEOUT=90_000_000_000L, SETTLE=1_000_000_000L;
    private static final long[] BACKOFF={10_000_000_000L,30_000_000_000L,60_000_000_000L};
    record Attempt(long id,int number){}
    private boolean down,settling,running,exhausted;
    private long due,restored,serial;
    private int attempts;
    private Attempt claimed;

    synchronized boolean dropped(long now){
        if(down)return false; // repeated native callbacks must not extend the grace period
        down=true;settling=false;due=now+TIMEOUT;attempts=0;exhausted=false;return true;
    }
    /** Initial auto-login already consumed attempt one. Retain no native grace when there's no session. */
    synchronized void initialFailure(long now){
        reset();down=true;attempts=1;due=now+BACKOFF[0];
    }
    synchronized void established(long now){
        reset();settling=true;restored=now;
    }
    /** Native recovery may supersede a queued fallback, but cannot supersede one replacing the session. */
    synchronized boolean nativeEstablished(long now){
        if(running)return false;
        established(now);return true;
    }
    synchronized boolean ready(long now){return !down&&(!settling||now-restored>=SETTLE);}
    synchronized boolean retrying(){return down&&!exhausted;}
    synchronized Attempt claim(long now){
        if(!retrying()||claimed!=null||now-due<0)return null;
        return claimed=new Attempt(++serial,++attempts);
    }
    synchronized boolean begin(Attempt attempt){
        if(!current(attempt)||running)return false;
        running=true;return true;
    }
    synchronized boolean current(Attempt attempt){return attempt!=null&&attempt.equals(claimed);}
    /** A failure leaves the watchdog armed even when there is no longer a Session or Player. */
    synchronized boolean failed(Attempt attempt,long now,boolean transientFailure){
        if(!current(attempt))return false;
        claimed=null;running=false;
        if(!transientFailure||attempts>BACKOFF.length){exhausted=true;return false;}
        due=now+BACKOFF[attempts-1];return true;
    }
    synchronized boolean succeeded(Attempt attempt,long now){
        if(!current(attempt))return false;
        established(now);return true;
    }
    synchronized void reset(){
        down=settling=running=exhausted=false;attempts=0;claimed=null;
    }
}
