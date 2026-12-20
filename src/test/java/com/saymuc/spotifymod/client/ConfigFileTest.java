package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfigFileTest {
    @TempDir Path directory;
    private Path path() { return directory.resolve("config.json"); }

    @Test void missingFileUsesDefaults() throws Exception {
        assertEquals(PlayerPreferences.DEFAULT, ConfigFile.read(path()));
    }

    @Test void roundTripWritesAllPreferencesButNotCredentials() throws Exception {
        var original = PlayerPreferences.DEFAULT.withDevice("Meu dispositivo 🎵", PlayerPreferences.Quality.VERY_HIGH)
                .withHud(false).withScreenPlayer(false).withLyrics(false)
                .withAppearance(PlayerPreferences.Format.CARD, PlayerPreferences.Size.LARGE)
                .withPosition(true, new PlayerPreferences.Position(.2, .8))
                .withPosition(false, new PlayerPreferences.Position(.9, .1));
        Files.writeString(directory.resolve("credentials.json"), "fixture-private");
        ConfigFile.write(path(), original);
        assertEquals(original, ConfigFile.read(path()));
        assertEquals("fixture-private", Files.readString(directory.resolve("credentials.json")));
        assertFalse(Files.readString(path()).contains("fixture-private"));
        try (var files = Files.list(directory)) {
            assertEquals(2, files.count(), "An atomic write must not leave temp files");
        }
    }

    @Test void invalidFieldsUseIndependentDefaultsAndClampPosition() throws Exception {
        Files.writeString(path(), """
            {"deviceName":12, "audioQuality":"INVALID","hudEnabled":false,"screenPlayerEnabled":"false",
             "format":"CARD","size":null,"hudPosition":{"x":2,"y":-2},"screenPosition":{"x":"bad","y":0.5}}
            """);
        var p = ConfigFile.read(path());
        assertEquals(PlayerPreferences.DEFAULT.deviceName(), p.deviceName());
        assertEquals(PlayerPreferences.Quality.NORMAL, p.audioQuality());
        assertFalse(p.hudEnabled());
        assertTrue(p.screenPlayerEnabled());
        assertEquals(PlayerPreferences.Format.CARD, p.format());
        assertEquals(PlayerPreferences.DEFAULT.size(), p.size());
        assertEquals(new PlayerPreferences.Position(1, 0), p.hudPosition());
        assertEquals(new PlayerPreferences.Position(0, .5), p.screenPosition());
    }

    @Test void malformedConfigIsPreservedAndRecovers() throws Exception {
        Files.writeString(path(), "not JSON");
        List<Exception> errors = new ArrayList<>();
        try (var store = new PreferencesStore(path(), errors::add)) {
            assertEquals(PlayerPreferences.DEFAULT, store.get());
            store.update(p -> p.withHud(false));
        }
        assertFalse(errors.isEmpty());
        assertFalse(ConfigFile.read(path()).hudEnabled());
        try (var files = Files.list(directory)) {
            var backup = files.filter(p -> p.getFileName().toString().startsWith("config.broken-")).findFirst().orElseThrow();
            assertEquals("not JSON", Files.readString(backup));
        }
    }

    @Test void burstOfUpdatesPersistsLatestSnapshotOnClose() throws Exception {
        List<Exception> errors = new ArrayList<>();
        PlayerPreferences expected;
        try (var store = new PreferencesStore(path(), errors::add)) {
            for (int i = 0; i < 200; i++) {
                int step = i;
                store.update(p -> p.withPosition(true, new PlayerPreferences.Position(step / 200.0, 1)));
            }
            expected = store.get();
        }
        assertEquals(List.of(), errors);
        assertEquals(expected, ConfigFile.read(path()));
    }

    @Test void oversizedFileIsRejected() throws Exception {
        Files.writeString(path(), " ".repeat(65537));
        assertThrows(java.io.IOException.class, () -> ConfigFile.read(path()));
    }
}
