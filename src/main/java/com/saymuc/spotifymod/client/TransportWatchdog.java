package com.saymuc.spotifymod.client;

/** A native socket timeout is not a login failure. Only an unresolved outage can spend the
 * single stored-session recovery budget for this world; no competing reconnect loop. */
final class TransportWatchdog {
    static final long TIMEOUT=90_000_000_000L, SETTLE=1_000_000_000L;
    private boolean down,spent,settling;
    private long since,restored;
    synchronized void dropped(long now){if(!down){down=true;since=now;}settling=false;}
    synchronized void established(long now){down=false;settling=true;restored=now;}
    synchronized boolean ready(long now){return !down&&(!settling||now-restored>=SETTLE);}
    synchronized boolean claim(long now){
        if(!down||spent||now-since<TIMEOUT)return false;spent=true;return true;
    }
    synchronized void reset(){down=spent=settling=false;}
}
