package com.saymuc.spotifymod.client;

import java.net.URI;
import java.util.Set;

/** Converts Spotify share links without accepting arbitrary hosts or malformed IDs. */
final class SpotifyUri {
    private static final Set<String> TYPES = Set.of("track", "album", "playlist", "artist", "episode", "show");
    private static final java.util.regex.Pattern CANONICAL_TRACK = java.util.regex.Pattern.compile("spotify:track:[A-Za-z0-9]{22}");
    private SpotifyUri() {}

    static String parse(String input) {
        if (input == null) throw new IllegalArgumentException("Missing Spotify link");
        String s = input.trim();
        if (s.startsWith("spotify:")) {
            String[] parts = s.split(":", -1);
            if (parts.length == 3 && TYPES.contains(parts[1]) && validId(parts[2])) return s;
        } else {
            try {
                URI uri = URI.create(s.startsWith("open.spotify.com/") ? "https://" + s : s);
                if (("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                        && "open.spotify.com".equalsIgnoreCase(uri.getHost())
                        && uri.getUserInfo() == null && uri.getPort() == -1) {
                    String[] parts = uri.getPath().split("/");
                    for (int i = 0; i + 1 < parts.length; i++) {
                        if (TYPES.contains(parts[i]) && validId(parts[i + 1]))
                            return "spotify:" + parts[i] + ":" + parts[i + 1];
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // Report the same user-facing error for malformed links.
            }
        }
        throw new IllegalArgumentException("Not a valid Spotify URI or link");
    }

    static boolean isCanonicalTrack(String uri) { return uri != null && CANONICAL_TRACK.matcher(uri).matches(); }

    /** Only a canonical track ID can become a clickable external Spotify link.
     * Never use a room-provided URL or automatically open a browser on a snapshot. */
    static URI officialTrackUri(String uri) {
        if (!isCanonicalTrack(uri)) return null;
        return URI.create("https://open.spotify.com/track/" + uri.substring("spotify:track:".length()));
    }

    private static boolean validId(String id) { return id.matches("[A-Za-z0-9]+"); }
}
