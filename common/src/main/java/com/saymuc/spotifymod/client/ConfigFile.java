package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Atomic JSON persistence. Only preferences are serialized; never account credentials. */
final class ConfigFile {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Gson COMPACT = new Gson();
    private static final long MAX_BYTES = 256 * 1024;

    static PlayerPreferences read(Path path) throws IOException {
        if (!Files.exists(path)) return PlayerPreferences.DEFAULT;
        if (Files.size(path) > MAX_BYTES) throw new IOException("Spotify config is too large");
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) throw new IOException("Spotify config must be a JSON object");
            return decode(root.getAsJsonObject());
        } catch (RuntimeException e) {
            throw new IOException("Invalid Spotify config", e);
        }
    }

    static PlayerPreferences decode(JsonObject json) {
        PlayerPreferences d = PlayerPreferences.DEFAULT;
        var format = value(json, "format", PlayerPreferences.Format.class, d.format());
        var size = value(json, "size", PlayerPreferences.Size.class, d.size());
        var profiles = HudProfileJson.decodeCollection(json.get("hudProfiles"),HudProfiles.defaults(format,size.scale));
        return new PlayerPreferences(string(json, "deviceName", d.deviceName()),
                value(json, "audioQuality", PlayerPreferences.Quality.class, d.audioQuality()),
                bool(json, "hudEnabled", d.hudEnabled()), bool(json, "screenPlayerEnabled", d.screenPlayerEnabled()),
                bool(json, "lyricsEnabled", d.lyricsEnabled()), value(json, "format", PlayerPreferences.Format.class, d.format()),
                value(json, "size", PlayerPreferences.Size.class, d.size()),
                position(json, "hudPosition", d.hudPosition()), position(json, "screenPosition", d.screenPosition()), profiles,
                bool(json,"shortcutLabelsEnabled",true));
    }

    private static String string(JsonObject root, String key, String fallback) {
        JsonElement e = root.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : fallback;
    }
    private static boolean bool(JsonObject root, String key, boolean fallback) {
        JsonElement e = root.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : fallback;
    }
    private static <T extends Enum<T>> T value(JsonObject root, String key, Class<T> type, T fallback) {
        try { return Enum.valueOf(type, string(root, key, fallback.name())); }
        catch (IllegalArgumentException e) { return fallback; }
    }
    private static PlayerPreferences.Position position(JsonObject root, String key, PlayerPreferences.Position fallback) {
        JsonElement e = root.get(key);
        if (e == null || !e.isJsonObject()) return fallback;
        return new PlayerPreferences.Position(number(e.getAsJsonObject(), "x", fallback.x()),
                number(e.getAsJsonObject(), "y", fallback.y()));
    }
    private static double number(JsonObject root, String key, double fallback) {
        JsonElement e = root.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return fallback;
        try {
            double result = e.getAsDouble();
            return Double.isFinite(result) ? result : fallback;
        } catch (NumberFormatException ex) { return fallback; }
    }

    static void write(Path path, PlayerPreferences preferences) throws IOException {
        Path directory = path.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "spotify-settings-", ".tmp");
        try {
            String json=GSON.toJson(preferences)+System.lineSeparator();
            if(json.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)json=COMPACT.toJson(preferences)+System.lineSeparator();
            if(json.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new IOException("Spotify config is too large");
            Files.writeString(temp,json,StandardCharsets.UTF_8);
            try { Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temp); }
    }
}
