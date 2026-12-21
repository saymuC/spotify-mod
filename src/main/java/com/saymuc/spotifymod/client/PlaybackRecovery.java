package com.saymuc.spotifymod.client;

/** Pure policy: never retry while disconnected, never spin on failed loads. */
final class PlaybackRecovery {
    static final long RETRY_DELAY=5_000_000_000L, LOAD_TIMEOUT=45_000_000_000L;
    record Retry(String uri,long position) {}
    private boolean disconnected, loading, stalled, exhausted;
    private long loadingSince, retryAt;
    private Retry pending;
    private int attempts;
    synchronized void dropped(){disconnected=true;}
    synchronized void established(long now){disconnected=false;if(pending!=null)retryAt=now+RETRY_DELAY;}
    synchronized boolean disconnected(){return disconnected;}
    synchronized boolean waiting(){return pending!=null;}
    synchronized void panic(String uri,long position,long now,boolean active){if(active||waiting())failed(uri,position,now);}
    synchronized void loading(long now){if(!loading){loading=true;loadingSince=now;stalled=false;}}
    synchronized boolean stalled(long now){
        if(!loading||stalled||now-loadingSince<LOAD_TIMEOUT)return false;
        stalled=true;return true;
    }
    synchronized void failed(String uri,long position,long now){
        loading=false;
        if(uri==null||!uri.startsWith("spotify:track:"))return;
        if(attempts>=2){pending=null;exhausted=true;return;}
        pending=new Retry(uri,Math.max(0,position));retryAt=now+RETRY_DELAY*(attempts+1);
    }
    synchronized Retry poll(long now){
        if(disconnected||loading||pending==null||now-retryAt<0)return null;
        Retry r=pending;pending=null;attempts++;return r;
    }
    synchronized void defer(Retry retry,long now){
        if(attempts>0)attempts--;
        pending=retry;retryAt=now+RETRY_DELAY;
    }
    synchronized void finished(){loading=false;stalled=false;pending=null;attempts=0;exhausted=false;}
    synchronized void cancel(){loading=false;stalled=false;pending=null;attempts=0;exhausted=false;}
    synchronized boolean exhausted(){return exhausted;}
    synchronized void reset(){cancel();disconnected=false;}
}
