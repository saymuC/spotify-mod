package com.saymuc.spotifymod.client;

import java.util.concurrent.TimeUnit;

/** Rejects overlapping loads without blocking the playback worker. */
final class PlaybackLoadGate {
    enum Decision { STARTED, BUSY, STALLED }
    private static final long TIMEOUT = TimeUnit.SECONDS.toNanos(45);
    private boolean loading;
    private long started;

    synchronized Decision tryBegin(long now) {
        if (loading) return now - started >= TIMEOUT ? Decision.STALLED : Decision.BUSY;
        loading = true;
        started = now;
        return Decision.STARTED;
    }

    synchronized void markLoading(long now){if(!loading){loading=true;started=now;}}

    synchronized boolean isLoading() { return loading; }

    synchronized void end() { loading = false; }
}
