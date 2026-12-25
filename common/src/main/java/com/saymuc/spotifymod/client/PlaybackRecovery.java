package com.saymuc.spotifymod.client;

/** Pure policy: never retry while disconnected, never spin on failed loads. */
final class PlaybackRecovery {
    static final long RETRY_DELAY=5_000_000_000L, LOAD_TIMEOUT=45_000_000_000L;
    record Retry(String uri,long position,boolean advance) {
        Retry(String uri,long position){this(uri,position,false);}
    }
    private boolean disconnected, loading, stalled, exhausted, advancing;
    private long loadingSince, retryAt;
    private Retry pending;
    private int attempts;
    synchronized void dropped(){disconnected=true;}
    synchronized void established(long now){disconnected=false;if(pending!=null)retryAt=now+RETRY_DELAY;}
    synchronized boolean disconnected(){return disconnected;}
    synchronized boolean waiting(){return pending!=null;}
    synchronized void panic(String uri,long position,long now,boolean active){panic(uri,position,now,active,false);}
    synchronized void panic(String uri,long position,long now,boolean active,boolean justEnded){
        // A normal end while online must never restart a finished song. If native autoplay
        // panics during the transport outage, continue its context instead of replaying it.
        if(advancing||pending!=null&&pending.advance()||disconnected&&justEnded)
            schedule(uri,position,now,true);
        else if(active||waiting())failed(uri,position,now);
    }
    synchronized void trackChanged(){advancing=false;}
    synchronized void loading(long now){if(!loading){loading=true;loadingSince=now;stalled=false;}}
    synchronized boolean stalled(long now){
        if(!loading||stalled||now-loadingSince<LOAD_TIMEOUT)return false;
        stalled=true;return true;
    }
    synchronized void failed(String uri,long position,long now){
        schedule(uri,position,now,advancing||pending!=null&&pending.advance());
    }
    private void schedule(String uri,long position,long now,boolean advance){
        loading=false;
        if(uri==null||!uri.startsWith("spotify:track:"))return;
        if(attempts>=2){pending=null;exhausted=true;advancing=false;return;}
        pending=new Retry(uri,Math.max(0,position),advance);retryAt=now+RETRY_DELAY*(attempts+1);
    }
    synchronized Retry poll(long now){
        if(disconnected||loading||pending==null||now-retryAt<0)return null;
        Retry r=pending;pending=null;attempts++;advancing=r.advance();return r;
    }
    synchronized void defer(Retry retry,long now){
        if(attempts>0)attempts--;
        pending=retry;advancing=false;retryAt=now+RETRY_DELAY;
    }
    synchronized void finished(){loading=false;stalled=false;pending=null;attempts=0;exhausted=false;advancing=false;}
    synchronized void cancel(){loading=false;stalled=false;pending=null;attempts=0;exhausted=false;advancing=false;}
    synchronized boolean exhausted(){return exhausted;}
    synchronized void reset(){cancel();disconnected=false;}
}
