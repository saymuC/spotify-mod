package com.saymuc.spotifymod.ui.animation;

/** Interruptible time-based scalar transition. All timestamps use the same monotonic clock. */
public final class Transition {
    public enum Motion { NORMAL, REDUCED, OFF }
    private double from, to;
    private long start, duration;
    public Transition(double initial) { if (!Double.isFinite(initial)) throw new IllegalArgumentException(); from = to = initial; }
    public double value(long now) {
        if (duration <= 0) return to;
        double t = Math.max(0, Math.min(1, ((double) now - start) / duration));
        return from + (to - from) * t * t * (3 - 2 * t);
    }
    public void target(double next, long now, long nanos, Motion motion) {
        if (!Double.isFinite(next) || nanos < 0 || motion == null) throw new IllegalArgumentException();
        from = value(now); to = next; start = now;
        duration = motion == Motion.OFF ? 0 : motion == Motion.REDUCED ? nanos / 4 : nanos;
    }
}
