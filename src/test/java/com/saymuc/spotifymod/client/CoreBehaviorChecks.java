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
        cache.failed("late");equal(true,cache.has("late"));cache.retry("late");equal(false,cache.has("late"));
        cache.retry("b");equal("recovered",cache.get("b"));
    }

    static void coverFallback(){
        List<String> fetched=new ArrayList<>();
        var bytes=CoverImages.fetchWithFallback("largest",()->"smaller",url->{
            fetched.add(url);return url.equals("largest")?null:new byte[]{7};
        });
        equal(List.of("largest","smaller"),fetched);equal((byte)7,bytes[0]);
        equal((byte)9,CoverImages.fetchWithFallback("",()->"metadata",url->new byte[]{9})[0]);
        equal((byte)8,CoverImages.fetchWithFallback("primary",()->{throw new AssertionError("unnecessary metadata");},url->new byte[]{8})[0]);
        equal((byte)7,CoverImages.fetchWithFallback("primary",()->"backup",url->{if(url.equals("primary"))throw new IllegalStateException();return new byte[]{7};})[0]);
        equal(null,CoverImages.fetchWithFallback("same",()->"same",url->null));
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
        String id="1234567890123456789abc";
        equal("https://open.spotify.com/track/"+id, SpotifyUri.officialTrackUri("spotify:track:"+id).toString());
        equal(null, SpotifyUri.officialTrackUri(null));
        for(String invalid:List.of("https://evil.example/track/"+id, "spotify:track:"+id+"/", "spotify:track:abc",
                "spotify:album:"+id, "spotify:track:"+id+"?next=https://evil.example"))
            equal(null, SpotifyUri.officialTrackUri(invalid));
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

    static void playbackLoadGate() {
        PlaybackLoadGate gate = new PlaybackLoadGate();
        equal(PlaybackLoadGate.Decision.STARTED, gate.tryBegin(0));
        equal(PlaybackLoadGate.Decision.BUSY, gate.tryBegin(44999 * MS));
        equal(PlaybackLoadGate.Decision.STALLED, gate.tryBegin(45000 * MS));
        equal(PlaybackLoadGate.Decision.STALLED, gate.tryBegin(60000 * MS));
        gate.end();
        equal(PlaybackLoadGate.Decision.STARTED, gate.tryBegin(60000 * MS));
    }

    static void lyricsRetryAndStaleResponses() {
        LyricsRequests requests = new LyricsRequests();
        var a = requests.begin("A", 0);
        equal(null, requests.begin("A", 100 * MS));
        equal(true, requests.complete(a, true, 500 * MS));
        equal(null, requests.begin("A", 20499 * MS));
        var retry = requests.begin("A", 20500 * MS);
        equal(true, retry != null);
        equal(true, requests.complete(retry, true, 21000 * MS));
        equal(null, requests.begin("A", 60000 * MS));
        var b = requests.begin("B", 60000 * MS);
        var newA = requests.begin("A", 60000 * MS);
        equal(false, requests.complete(b, false, 60000 * MS));
        equal(false, requests.complete(a, false, 60000 * MS));
        equal(true, requests.complete(newA, false, 60000 * MS));
        equal(null, requests.begin("A", 120000 * MS));
        requests.reset();
        equal(true, requests.begin("A", 120000 * MS) != null);
    }

    static void libraryLoadingStatus() {
        equal("Carregando suas playlists...", LibraryView.status(true, LookupResult.Status.SUCCESS, true, true));
        equal("Nenhuma playlist encontrada.", LibraryView.status(false, LookupResult.Status.SUCCESS, true, true));
        equal("Nenhuma playlist com esse nome.", LibraryView.status(false, LookupResult.Status.SUCCESS, false, true));
        equal("", LibraryView.status(false, LookupResult.Status.SUCCESS, false, false));
        equal("Falha ao carregar biblioteca.", LibraryView.status(false, LookupResult.Status.FAILED, true, true));
    }

    static void paginationAndBatches() {
        try {
            List<Integer> offsets = new ArrayList<>();
            var result = PlaylistPages.read(offset -> {
                offsets.add(offset);
                return offset == 0
                        ? new PlaylistPages.Page(0, true, "rev", List.of("track:a", "folder", "track:b"))
                        : new PlaylistPages.Page(3, false, "rev", List.of("track:a", "track:c"));
            }, "track:");
            equal(List.of(0, 3), offsets);
            equal(List.of("track:a", "track:b", "track:a", "track:c"), result.items());
            equal(LookupResult.Status.SUCCESS, result.status());
            var repeated = PlaylistPages.read(offset -> new PlaylistPages.Page(0, true, "rev", List.of("track:a")), "track:");
            equal(LookupResult.Status.PARTIAL, repeated.status());
            equal(List.of("track:a"), repeated.items());
            var broken = PlaylistPages.read(offset -> {
                if (offset > 0) throw new java.io.IOException("temporary outage");
                return new PlaylistPages.Page(0, true, "rev", List.of("track:a"));
            }, "track:");
            equal(LookupResult.Status.PARTIAL, broken.status());
            equal(List.of("track:a"), broken.items());
            var changed = PlaylistPages.read(offset -> new PlaylistPages.Page(offset, true, "" + offset, List.of("track:a")), "track:");
            equal(LookupResult.Status.PARTIAL, changed.status());
            equal(List.of("track:a"), changed.items());
            var empty = PlaylistPages.read(offset -> new PlaylistPages.Page(offset, true, "rev", List.of()), "track:");
            equal(LookupResult.Status.PARTIAL, empty.status());
            List<String> uris = new ArrayList<>();
            for (int i = 0; i < 201; i++) uris.add("track:" + i);
            uris.add("track:0");
            uris.add("");
            var batches = PlaylistPages.batches(uris);
            equal(List.of(100, 100, 1), batches.stream().map(List::size).toList());
            equal("track:200", batches.get(2).get(0));
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }

    public static void main(String[] args) {
        evictionAndReload();coverFallback();
        failuresExpireAndStayBounded();
        searchOutcomes();
        shareLinks();
        clockBehavior();
        stateAndWrapping();
        playbackLoadGate();
        lyricsRetryAndStaleResponses();
        libraryLoadingStatus();
        paginationAndBatches();
        System.out.println("PASS: 11 dependency-free behavioral scenarios");
    }
}
