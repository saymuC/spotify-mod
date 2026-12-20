package com.saymuc.spotifymod.client;

import java.util.concurrent.TimeUnit;

/** Bounded retry and request identity, including A -> B -> A transitions. */
final class LyricsRequests {
    record Ticket(String uri, long generation) {}
    private String uri = "";
    private long generation;
    private int attempts;
    private boolean pending;
    private boolean retry;
    private long failedAt;

    synchronized Ticket begin(String track, long now) {
        if (!uri.equals(track)) {
            reset();
            uri = track;
        }
        if (track.isEmpty() || pending || attempts >= 2
                || (attempts > 0 && (!retry || now - failedAt < TimeUnit.SECONDS.toNanos(20)))) return null;
        attempts++;
        pending = true;
        return new Ticket(track, ++generation);
    }

    synchronized boolean complete(Ticket ticket, boolean failed, long now) {
        if (!pending || generation != ticket.generation() || !uri.equals(ticket.uri())) return false;
        pending = false;
        retry = failed;
        failedAt = now;
        return true;
    }

    synchronized void reset() {
        uri = "";
        generation++;
        attempts = 0;
        pending = false;
        retry = false;
    }
}
