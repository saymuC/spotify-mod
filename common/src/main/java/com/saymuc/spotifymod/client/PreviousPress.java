package com.saymuc.spotifymod.client;

import java.util.concurrent.TimeUnit;

/** First tap restarts, the second within 400 ms requests the preceding track. */
final class PreviousPress {
    enum Action { RESTART, PREVIOUS }
    private static final long WINDOW = TimeUnit.MILLISECONDS.toNanos(400);
    private boolean armed;
    private long at;
    private String uri = "";

    Action press(String track, long now) {
        if (armed && uri.equals(track) && now - at >= 0 && now - at <= WINDOW) {
            reset();
            return Action.PREVIOUS;
        }
        armed = true;
        uri = track;
        at = now;
        return Action.RESTART;
    }

    void reset() { armed = false; uri = ""; }
}
