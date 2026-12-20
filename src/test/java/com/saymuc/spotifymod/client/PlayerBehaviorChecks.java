package com.saymuc.spotifymod.client;

import java.util.Random;
import java.util.concurrent.TimeUnit;

/** Real deterministic behavior checks, runnable with or without Gradle/Minecraft. */
public final class PlayerBehaviorChecks {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void eq(Object expected, Object actual) {
        check(java.util.Objects.equals(expected, actual), "Expected " + expected + ", got " + actual);
    }
    private static final PlayerPreferences D = PlayerPreferences.DEFAULT;

    static void previousPress() {
        var previous = new PreviousPress();
        long ms = TimeUnit.MILLISECONDS.toNanos(1);
        eq(PreviousPress.Action.RESTART, previous.press("a", 0));
        eq(PreviousPress.Action.PREVIOUS, previous.press("a", 400 * ms));
        eq(PreviousPress.Action.RESTART, previous.press("a", 401 * ms));
        eq(PreviousPress.Action.RESTART, previous.press("a", 802 * ms));
        eq(PreviousPress.Action.RESTART, previous.press("b", 803 * ms));
        eq(PreviousPress.Action.PREVIOUS, previous.press("b", 900 * ms));
        previous.reset();
        eq(PreviousPress.Action.RESTART, previous.press("b", 901 * ms));
    }

    static void keyPressPolicy() {
        var policy = new KeyPressPolicy();
        eq(1, policy.presses(1, true, true));
        eq(0, policy.presses(15, true, true));
        eq(0, policy.presses(0, false, true));
        eq(2, policy.presses(2, false, true));
        eq(0, policy.presses(3, true, false));
        eq(0, policy.presses(1, true, true));
        eq(0, policy.presses(0, false, true));
        eq(1, policy.presses(1, false, true));
    }

    static void preferences() {
        eq("Minecraft (Spotify Mod)", new PlayerPreferences(null, null, true, true, true,
                null, null, null, null).deviceName());
        eq("Device", D.withDevice("  Device\n\t", PlayerPreferences.Quality.HIGH).deviceName());
        eq(64, D.withDevice("🎵".repeat(100), PlayerPreferences.Quality.NORMAL).deviceName().codePointCount(0, 128));
        var changed = D.withPosition(true, new PlayerPreferences.Position(3, -2)).withLyrics(false);
        eq(new PlayerPreferences.Position(1, 0), changed.hudPosition());
        eq(D.screenPosition(), changed.screenPosition());
        eq(false, changed.lyricsEnabled());
        eq(true, D.lyricsEnabled());
        eq(new PlayerPreferences.Position(0, 0), new PlayerPreferences.Position(Double.NaN, Double.POSITIVE_INFINITY));
    }

    static void geometryAndHitboxes() {
        PanelLayout.Action[] actions = {PanelLayout.Action.PREVIOUS, PanelLayout.Action.TOGGLE, PanelLayout.Action.NEXT,
                PanelLayout.Action.VOLUME_DOWN, PanelLayout.Action.VOLUME_UP, PanelLayout.Action.LYRICS};
        for (var format : PlayerPreferences.Format.values()) for (var size : PlayerPreferences.Size.values()) {
            for (int width : new int[]{1, 80, 160, 320, 854, 1920}) for (int height : new int[]{1, 100, 180, 480, 1080}) {
                for (var pos : new PlayerPreferences.Position[]{new PlayerPreferences.Position(0, 0),
                        new PlayerPreferences.Position(.5, .5), new PlayerPreferences.Position(1, 1)}) {
                    var p = PanelLayout.place(format, size, pos, width, height);
                    var t = p.template();
                    check(p.x() >= 0 && p.y() >= 0 && p.scale() > 0, "Invalid origin/scale");
                    check(p.x() + t.width() * p.scale() <= width + 1e-8, "Outside viewport horizontally");
                    check(p.y() + t.height() * p.scale() <= height + 1e-8, "Outside viewport vertically");
                    for (int i = 0; i < actions.length; i++) {
                        var r = t.control(i);
                        check(r.x() >= 0 && r.x() + r.w() <= t.width() && r.y() + r.h() <= t.height(), "Control clipped");
                        eq(actions[i], p.action(p.x() + (r.x() + r.w() / 2.0) * p.scale(),
                                p.y() + (r.y() + r.h() / 2.0) * p.scale()));
                    }
                    eq(PanelLayout.Action.DRAG, p.action(p.x() + 5 * p.scale(), p.y() + 5 * p.scale()));
                    var bar = t.progress();
                    eq(PanelLayout.Action.SEEK, p.action(p.x() + (bar.x() + 1) * p.scale(), p.y() + (bar.y() + 1) * p.scale()));
                    check(Math.abs(p.seekFraction(p.x() + (bar.x() + bar.w() / 2.0) * p.scale()) - .5) < 1e-8, "Seek mismatch");
                    check(!p.contains(p.x() - 1, p.y()), "Outside hit was intercepted");
                }
            }
        }
    }

    static void dragCapture() {
        var pointer = new PanelPointer();
        var start = new PlayerPreferences.Position(.5, .5);
        var p = PanelLayout.place(D.format(), D.size(), start, 800, 600);
        eq(false, pointer.press(p, 0, 0, 0, start));
        eq(false, pointer.drag(p, p.x() + 10, p.y() + 5, 0));
        eq(false, pointer.release(0).consumed());
        eq(true, pointer.press(p, p.x() + 10, p.y() + 5, 0, start));
        eq(true, pointer.drag(p, -500, -500, 0));
        eq(new PlayerPreferences.Position(0, 0), pointer.preview(start));
        eq(true, pointer.drag(p, 2000, 2000, 0));
        eq(new PlayerPreferences.Position(1, 1), pointer.preview(start));
        var released = pointer.release(0);
        eq(true, released.consumed());
        eq(new PlayerPreferences.Position(1, 1), released.position());
        eq(false, pointer.release(0).consumed());
        var control = p.template().control(2);
        eq(true, pointer.press(p, p.x() + (control.x() + 1) * p.scale(), p.y() + (control.y() + 1) * p.scale(), 0, start));
        eq(true, pointer.drag(p, -100, -100, 0));
        eq(null, pointer.release(0).position());
        eq(start, pointer.preview(start));

        // A right-click inside the overlay is consumed but never moves it.
        eq(true, pointer.press(p, p.x() + 10, p.y() + 5, 1, start));
        eq(true, pointer.drag(p, 0, 0, 1));
        eq(null, pointer.release(1).position());
        eq(start, pointer.preview(start));
    }

    static void boundedGeometryPerformance() {
        var random = new Random(43);
        var formats = PlayerPreferences.Format.values();
        var sizes = PlayerPreferences.Size.values();
        var pos = new PlayerPreferences.Position(.35, .8);
        long count = 0;
        // Warmup then exercise more than 100k layouts with changing resolutions. This measures
        // pure layout work, NOT GPU/render FPS or Spotify decoding.
        for (int i = 0; i < 120_000; i++) {
            int w = 80 + random.nextInt(1920), h = 80 + random.nextInt(1080);
            var p = PanelLayout.place(formats[i % formats.length], sizes[i % sizes.length], pos, w, h);
            if (p.contains(p.x() + .1, p.y() + .1)) count++;
            check(p.scale() > 0, "Invalid calculated scale");
        }
        eq(120_000L, count);
    }

    public static void main(String[] args) {
        previousPress();
        keyPressPolicy();
        preferences();
        geometryAndHitboxes();
        dragCapture();
        long start = System.nanoTime();
        boundedGeometryPerformance();
        System.out.printf("PASS: 6 player behavioral scenarios; 120,000 layouts in %.1f ms%n", (System.nanoTime() - start) / 1_000_000.0);
    }
}
