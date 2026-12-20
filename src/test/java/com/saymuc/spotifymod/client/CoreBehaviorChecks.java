package com.saymuc.spotifymod.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/** Dependency-free behavioral checks, also called by JUnit in the regular Gradle suite. */
public final class CoreBehaviorChecks {
    private static final long MS = 1_000_000;
    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual))
            throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    static void evictionAndReload() {
        List<String> released = new ArrayList<>();
        CoverCache<String, String> cache = new CoverCache<>(2, 30, () -> 0, released::add);
        cache.put("a", "tex-a");
        cache.put("b", "tex-b");
        equal("tex-a", cache.get("a"));
        cache.put("c", "tex-c");
        equal(List.of("tex-b"), released);
        equal(false, cache.has("b"));
        cache.put("b", "tex-b-new");
        equal("tex-b-new", cache.get("b"));
        equal(List.of("tex-b", "tex-a"), released);
        cache.clear();
        equal(List.of("tex-b", "tex-a", "tex-c", "tex-b-new"), released);
        equal(false, cache.has("b"));
    }

    static void failuresExpireAndStayBounded() {
        AtomicLong clock = new AtomicLong();
        CoverCache<String, String> cache = new CoverCache<>(2, 30, clock::get, v -> {});
        cache.failed("a");
        clock.set(29);
        equal(true, cache.has("a"));
        clock.set(30);
        equal(false, cache.has("a"));
        cache.failed("a");
        cache.failed("b");
        cache.failed("c");
        equal(false, cache.has("a"));
        equal(true, cache.has("b"));
        cache.put("b", "recovered");
        equal("recovered", cache.get("b"));
        clock.set(60);
        equal(false, cache.has("c"));
        equal(true, cache.has("b"));
    }

    static void searchOutcomes() {
        var ok = LookupResult.success(List.of("a", "b"));
        var empty = LookupResult.<String>success(List.of());
        var failed = LookupResult.<String>failure();
        equal(LookupResult.Status.SUCCESS, LookupResult.combine(List.of(empty, empty)).status());
        equal(LookupResult.Status.FAILED, LookupResult.combine(List.of(failed, failed)).status());
        var result = LookupResult.combine(List.of(ok, failed, LookupResult.success(List.of("b", "c"))));
        equal(LookupResult.Status.PARTIAL, result.status());
        equal(List.of("a", "b", "b", "c"), result.items());
        var source = new ArrayList<>(List.of("original"));
        var snapshot = LookupResult.success(source);
        source.clear();
        equal(List.of("original"), snapshot.items());
    }

    static void shareLinks() {
        equal("spotify:track:Ab12", SpotifyUri.parse("https://open.spotify.com/intl-pt/track/Ab12?si=xyz#ignored"));
        equal("spotify:playlist:abc", SpotifyUri.parse("open.spotify.com/playlist/abc"));
        equal("spotify:album:x", SpotifyUri.parse(" spotify:album:x "));
        for (String invalid : List.of("https://evil.test/open.spotify.com/track/abc",
                "https://open.spotify.com.evil.test/track/abc",
                "https://open.spotify.com@evil.test/track/abc", "spotify:track:",
                "spotify:unknown:abc", "spotify:track:abc?bad", "https://open.spotify.com/track/abc%20def")) {
            try {
                SpotifyUri.parse(invalid);
                throw new AssertionError("Accepted invalid link: " + invalid);
            } catch (IllegalArgumentException expected) { }
        }
    }

    static void clockBehavior() {
        Playhead clock = new Playhead();
        equal(5000L, clock.update(5000, true, 0));
        equal(5342L, clock.update(5000, true, 1000 * MS));
        equal(5350L, clock.sample(3000 * MS));
        clock.anchor(5100, 3000 * MS);
        equal(5100L, clock.sample(4000 * MS));
        equal(5100L, clock.update(5100, false, 4000 * MS));
        equal(5100L, clock.sample(5000 * MS));
        clock.update(5100, true, 5000 * MS);
        equal(5200L, clock.sample(5100 * MS));
        equal(20000L, clock.update(20000, true, 5200 * MS));
        clock.reset();
        equal(0L, clock.sample(9999 * MS));
        equal(50L, clock.update(50, true, 10000 * MS));
    }

    static void stateAndWrapping() {
        PlaybackState original = PlaybackState.EMPTY.withTrack("a", "title", "artist", "album", 5000, "cover")
                .withPlaying(true).withVolume(20).withPosition(1000);
        PlaybackState next = original.withUri("b");
        equal("a", original.uri());
        equal(1000L, original.positionMs());
        equal("b", next.uri());
        equal(0L, next.positionMs());
        equal(20, next.volume());
        equal(true, next.playing());
        equal(List.of("abc", "def", "gh"), TextWrap.wrap("abcdef gh", 3, String::length));
    }

    public static void main(String[] args) {
        evictionAndReload();
        failuresExpireAndStayBounded();
        searchOutcomes();
        shareLinks();
        clockBehavior();
        stateAndWrapping();
        System.out.println("PASS: 6 dependency-free behavioral scenarios");
    }
}
