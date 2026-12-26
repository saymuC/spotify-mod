package com.saymuc.spotifymod.audio;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.concurrent.*;

/**
 * Serves explicitly registered local recordings. No upstream fetches, search, redirects,
 * arbitrary paths, or access to personal streaming accounts.
 */
public final class RoomAudioServer implements AutoCloseable {
    static final long MAX_BYTES = 160L * 1024 * 1024, MAX_DURATION = 3_600_000L;
    static final String TRACK = "spotify:track:[A-Za-z0-9]{22}";
    private final HttpServer server;
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(24, 24, 0L,
        TimeUnit.SECONDS, new ArrayBlockingQueue<>(32), new ThreadPoolExecutor.AbortPolicy());
    private final Semaphore streams = new Semaphore(16);
    private final Map<String, Entry> catalog;

    private record Entry(Path path, long duration, long size, long modified) {}

    RoomAudioServer(Path directory, int port) throws IOException {
        catalog = load(directory);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 32);
        server.setExecutor(workers);
        server.createContext("/stream", this::stream);
        server.createContext("/health", x -> {
            try (x) {
                if (!"GET".equals(x.getRequestMethod()) || !"/health".equals(x.getRequestURI().getRawPath()))
                    reply(x, 404);
                else reply(x, 204);
            }
        });
    }
    void start() { server.start(); }
    int port() { return server.getAddress().getPort(); }
    int size() { return catalog.size(); }
    @Override public void close() { server.stop(0); workers.shutdownNow(); }

    static void init(Path directory) throws IOException {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("catalog.tsv"),
            "# spotify_uri\tduration_ms\tlocal_mp3_filename\tauthorization\n" +
            "# Register only your own recordings or recordings explicitly licensed for public streaming.\n" +
            "# Exactly identify the same recording and duration; do not register a cover or another edit.\n" +
            "# Use TAB separators. Keep MP3 files in this directory. No URLs.\n",
            StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
    }

    private static Map<String, Entry> load(Path directory) throws IOException {
        Path root = directory.toRealPath();
        Path manifest = root.resolve("catalog.tsv");
        if (!Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS) || Files.size(manifest) > 2_000_000)
            throw new IOException("Invalid catalog.tsv");
        Map<String, Entry> entries = new HashMap<>();
        int lineNo = 0;
        try (BufferedReader reader = Files.newBufferedReader(manifest, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] fields = line.split("\t", -1);
                if (fields.length != 4 || !fields[0].matches(TRACK) || fields[3].isBlank()
                        || !fields[2].matches("[^/\\\\:]+\\.[mM][pP]3"))
                    throw new IOException("Invalid catalog row " + lineNo);
                long duration;
                try { duration = Long.parseLong(fields[1]); }
                catch (NumberFormatException e) { throw new IOException("Invalid duration at row " + lineNo); }
                Path path = root.resolve(fields[2]);
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().getParent().equals(root))
                    throw new IOException("Missing or unsafe local MP3 at row " + lineNo);
                // The operator explicitly attests recording identity, duration and rights in the manifest.
                BasicFileAttributes attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (duration < 1000 || duration > MAX_DURATION || attrs.size() < 1 || attrs.size() > MAX_BYTES)
                    throw new IOException("Invalid file size or duration at row " + lineNo);
                if (entries.putIfAbsent(fields[0], new Entry(path, duration, attrs.size(), attrs.lastModifiedTime().toMillis())) != null)
                    throw new IOException("Duplicate Spotify URI at row " + lineNo);
            }
        }
        return Map.copyOf(entries);
    }

    private static Map<String, String> query(String raw) {
        if (raw == null || raw.length() > 8192) throw new IllegalArgumentException();
        Map<String, String> values = new HashMap<>();
        for (String field : raw.split("&", -1)) {
            int sep = field.indexOf('=');
            if (sep < 1) throw new IllegalArgumentException();
            String name = URLDecoder.decode(field.substring(0, sep), StandardCharsets.UTF_8);
            String value = URLDecoder.decode(field.substring(sep + 1), StandardCharsets.UTF_8);
            if (!Set.of("uri", "title", "artist", "durationMs", "startMs").contains(name)
                    || values.putIfAbsent(name, value) != null || value.length() > 512)
                throw new IllegalArgumentException();
        }
        return values;
    }

    private void stream(HttpExchange x) {
        boolean acquired = false;
        try (x) {
            if (!"/stream".equals(x.getRequestURI().getRawPath())) { reply(x, 404); return; }
            if (!"GET".equals(x.getRequestMethod())) { x.getResponseHeaders().set("Allow", "GET"); reply(x, 405); return; }
            String track; long duration, start;
            try {
                Map<String, String> q = query(x.getRequestURI().getRawQuery());
                track = q.get("uri");
                duration = Long.parseLong(q.get("durationMs"));
                start = Long.parseLong(q.get("startMs"));
                if (track == null || !track.matches(TRACK) || duration < 1000 || duration > MAX_DURATION || start < 0 || start >= duration)
                    throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) { reply(x, 400); return; }
            Entry entry = catalog.get(track);
            if (entry == null || start >= entry.duration || Math.abs(duration - entry.duration) > Math.min(2000, Math.max(500, duration / 100))) {
                reply(x, 404); return;
            }
            if (!streams.tryAcquire()) { reply(x, 503); return; }
            acquired = true;
            BasicFileAttributes attrs;
            try {
                attrs = Files.readAttributes(entry.path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (!attrs.isRegularFile() || attrs.size() != entry.size || attrs.lastModifiedTime().toMillis() != entry.modified
                    || !entry.path.toRealPath().equals(entry.path)) { reply(x, 410); return; }
            } catch (IOException e) { reply(x, 410); return; }
            try (InputStream in = Files.newInputStream(entry.path, LinkOption.NOFOLLOW_LINKS)) {
                x.getResponseHeaders().set("Content-Type", "audio/mpeg");
                x.getResponseHeaders().set("X-Room-Track-Uri", track);
                x.getResponseHeaders().set("X-Room-Duration-Ms", Long.toString(entry.duration));
                // Send the original MP3 unchanged. Client decodes/skips to the authoritative room position.
                x.getResponseHeaders().set("X-Room-Start-Ms", "0");
                safetyHeaders(x);
                x.sendResponseHeaders(200, entry.size);
                try (OutputStream out = x.getResponseBody()) {
                    byte[] buffer = new byte[32 * 1024];
                    long remaining = entry.size;
                    while (remaining > 0) {
                        int n = in.read(buffer, 0, (int)Math.min(remaining, buffer.length));
                        if (n < 0) break;
                        out.write(buffer, 0, n);
                        remaining -= n;
                    }
                }
            }
        } catch (IOException ignored) {
            // A disconnect or read error ends this stream, without logging paths or user metadata.
        } finally { if (acquired) streams.release(); }
    }
    private static void safetyHeaders(HttpExchange x) {
        x.getResponseHeaders().set("Cache-Control", "no-store");
        x.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
    }
    private static void reply(HttpExchange x, int status) throws IOException {
        safetyHeaders(x);
        x.sendResponseHeaders(status, -1);
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 2 && "--init".equals(args[0])) {
            init(Path.of(args[1]));
            System.out.println("Created catalog.tsv. Add authorized local MP3s and register them in the catalog.");
            return;
        }
        if (args.length < 1 || args.length > 2 || args[0].startsWith("--")) {
            System.out.println("Java 21+ | java -jar spotify-room-audio.jar --init room-audio\n"
                + "java -jar spotify-room-audio.jar room-audio [port=8789]\n"
                + "Local-only /stream and /health. Use a trusted HTTPS reverse proxy for remote clients.");
            return;
        }
        int port = args.length == 2 ? Integer.parseInt(args[1]) : 8789;
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid port");
        RoomAudioServer source = new RoomAudioServer(Path.of(args[0]), port);
        Runtime.getRuntime().addShutdownHook(new Thread(source::close));
        source.start();
        System.out.println("Authorized room audio: http://127.0.0.1:" + source.port() + "/stream | tracks: " + source.size());
        if (source.size() == 0) System.out.println("Catalog is empty; requests will return 404 until configured and restarted.");
    }
}
