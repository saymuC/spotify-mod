package com.saymuc.spotifymod.audio;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;

public final class RoomAudioServerChecks {
    static final String ID = "spotify:track:0000000000000000000000";
    static final String QUERY = "?uri=" + ID + "&title=Fixture&artist=Fixture&durationMs=10000&startMs=6000";
    static void check(boolean value, String label) { if (!value) throw new AssertionError(label); }
    static HttpResponse<byte[]> get(HttpClient client, String url) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("room-audio-check");
        try {
            RoomAudioServer.init(root);
            try (RoomAudioServer empty = new RoomAudioServer(root, 0)) {
                check(empty.size() == 0, "empty catalog");
            }
            Path manifest = root.resolve("catalog.tsv"), recording = root.resolve("fixture.mp3");
            byte[] fixture = {1, 3, 7, 9}; // transport-only fixture, not a recording.
            Files.write(recording, fixture);
            String row = ID + "\t10000\tfixture.mp3\tSynthetic test fixture\n";
            Files.writeString(manifest, row);
            try (RoomAudioServer source = new RoomAudioServer(root, 0)) {
                source.start();
                String base = "http://127.0.0.1:" + source.port();
                HttpClient client = HttpClient.newHttpClient();
                check(get(client, base + "/health").statusCode() == 204, "health");
                var response = get(client, base + "/stream" + QUERY);
                check(response.statusCode() == 200 && Arrays.equals(response.body(), fixture), "byte integrity");
                check(response.headers().firstValue("Content-Type").orElse("").equals("audio/mpeg"), "content type");
                check(response.headers().firstValue("X-Room-Track-Uri").orElse("").equals(ID), "exact track");
                check(response.headers().firstValue("X-Room-Duration-Ms").orElse("").equals("10000"), "duration");
                check(response.headers().firstValue("X-Room-Start-Ms").orElse("").equals("0"), "no false seek offset");
                check(get(client, base + "/stream" + QUERY.replace(ID, "spotify:track:1111111111111111111111")).statusCode() == 404, "unknown track");
                check(get(client, base + "/stream" + QUERY.replace("durationMs=10000", "durationMs=12000")).statusCode() == 404, "duration mismatch");
                check(get(client, base + "/stream" + QUERY.replace("startMs=6000", "startMs=-1")).statusCode() == 400, "negative seek");
                check(get(client, base + "/stream" + QUERY + "&url=https%3A%2F%2Fexample.org").statusCode() == 400, "no external URL");
                check(get(client, base + "/stream" + QUERY + "&uri=" + ID).statusCode() == 400, "duplicate query");
                check(get(client, base + "/stream/other" + QUERY).statusCode() == 404, "exact route");
                Files.write(recording, new byte[2]);
                check(get(client, base + "/stream" + QUERY).statusCode() == 410, "changed local file");
            }
            for (String bad : List.of(row + row, row.replace("fixture.mp3", "../fixture.mp3"),
                    row.replace("Synthetic test fixture", ""), row.replace("fixture.mp3", "https://example.org/fixture.mp3"))) {
                Files.writeString(manifest, bad);
                try (RoomAudioServer unused = new RoomAudioServer(root, 0)) {
                    throw new AssertionError("unsafe manifest accepted");
                } catch (IOException expected) { }
            }
            System.out.println("Room audio server checks passed (14 checks).");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
