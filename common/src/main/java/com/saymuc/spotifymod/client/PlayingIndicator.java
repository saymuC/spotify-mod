package com.saymuc.spotifymod.client;

/** Monotonic, cheap visualizer (not measured PCM amplitude). Stable when paused or buffering. */
final class PlayingIndicator {
    static final int GREEN=0xFF35CF86;
    static boolean selected(String uri,PlaybackState state) {
        return uri!=null&&!uri.isEmpty()&&uri.equals(state.uri());
    }
    static double height(int bar,long nanos,boolean animate) {
        if(!animate)return .18;
        double seconds=nanos/1_000_000_000.0;
        double phase=bar*1.85;
        return .19+.81*(.5+.5*Math.sin(seconds*(3.4+bar*.55)+phase));
    }
}
