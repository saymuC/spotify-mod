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

    @Test void transparentColorRoundTrip(){
        var p=HudProfile.defaults(PlayerPreferences.Format.COMPACT,1).withColor(HudProfile.Element.PLAY,true,0);
        var imported=HudProfileJson.importProfile(HudProfileJson.exportProfile(p));
        assertEquals(0,imported.colors().resolve(HudProfile.Element.PLAY,true,0xFF334455));
        assertEquals(p.colors(),imported.colors());
    }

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
        assertEquals(p.hudPosition(), p.screenPosition());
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

    @Test void profilesRoundTripAndVersionedImport() throws Exception {
        var d=PlayerPreferences.DEFAULT;
        var profile=d.profile().rename("Noite 🎵","★").withPalette(HudProfile.Palette.ROSE)
                .withScale(1.37).withBox(HudProfile.Element.COVER,new HudProfile.Box(.2,.2,.3,.4,false));
        var prefs=d.withProfiles(d.hudProfiles().add(profile));
        ConfigFile.write(path(),prefs);
        assertEquals(prefs,ConfigFile.read(path()));
        String json=HudProfileJson.exportProfile(prefs.profile());
        assertFalse(json.contains("deviceName"));assertFalse(json.contains("credential"));
        var imported=HudProfileJson.importProfile(json);
        assertNotEquals(prefs.profile().id(),imported.id());
        assertEquals(prefs.profile().name(),imported.name());
        assertEquals(prefs.profile().emoji(),imported.emoji());
        assertEquals(prefs.profile().elements(),imported.elements());
        assertEquals(prefs.profile().palette(),imported.palette());
        assertEquals(prefs.profile().scale(),imported.scale());
    }

    @Test void individualRgbSurvivesConfigExportImportAndOldProfiles() throws Exception {
        var d=PlayerPreferences.DEFAULT;
        var original=d.profile().withColor(HudProfile.Element.TITLE,false,0x123456)
                .withColor(HudProfile.Element.PROGRESS,true,0xABCDEF)
                .withColor(null,true,0x101010);
        ConfigFile.write(path(),d.withProfile(original));
        assertEquals(original,ConfigFile.read(path()).profile());
        assertEquals(original.colors(),HudProfileJson.importProfile(HudProfileJson.exportProfile(original)).colors());
        var legacy=com.google.gson.JsonParser.parseString(HudProfileJson.exportProfile(original)).getAsJsonObject();
        legacy.getAsJsonObject("profile").remove("colors");
        assertEquals(HudProfile.Colors.DEFAULT,HudProfileJson.importProfile(legacy.toString()).colors());
        var malformed=com.google.gson.JsonParser.parseString(HudProfileJson.exportProfile(original)).getAsJsonObject();
        malformed.getAsJsonObject("profile").getAsJsonObject("colors").getAsJsonObject("foregrounds").addProperty("TITLE","red");
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile(malformed.toString()));
    }

    @Test void independentFormatsSurviveConfigAndShare() throws Exception {
        var d=PlayerPreferences.DEFAULT;
        var compact=d.profile().withColor(HudProfile.Element.TITLE,false,0x123456);
        var simple=compact.withFormat(PlayerPreferences.Format.SIMPLE,1)
                .withBox(HudProfile.Element.INDICATOR,new HudProfile.Box(.7,.4,.2,.2,true))
                .withColor(HudProfile.Element.INDICATOR,false,0xABCDEF);
        ConfigFile.write(path(),d.withProfile(simple));
        assertEquals(simple,ConfigFile.read(path()).profile());
        var imported=HudProfileJson.importProfile(HudProfileJson.exportProfile(simple));
        assertEquals(simple.savedFormats(),imported.savedFormats());
        assertEquals(compact.colors(),imported.withFormat(PlayerPreferences.Format.COMPACT,.8).colors());
        assertEquals(simple.colors(),imported.colors());
        var malformed=com.google.gson.JsonParser.parseString(HudProfileJson.exportProfile(simple)).getAsJsonObject();
        malformed.getAsJsonObject("profile").getAsJsonObject("savedFormats").getAsJsonObject("COMPACT")
                .getAsJsonObject("colors").getAsJsonObject("foregrounds").addProperty("TITLE","bad");
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile(malformed.toString()));
    }
    @Test void rejectsMalformedOrUnsupportedProfileImport() {
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile("{}"));
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile("[]"));
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile("x".repeat(33000)));
        String json=HudProfileJson.exportProfile(PlayerPreferences.DEFAULT.profile());
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile(json.replace("\"version\": 1","\"version\": 2")));
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile(json.replace("COMPACT","UNKNOWN")));
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile(json.replace("\"scale\": 0.8","\"scale\": \"NaN\"")));
    }
    @Test void oversizedFileIsRejected() throws Exception {
        Files.writeString(path(), " ".repeat(262145));
        assertThrows(java.io.IOException.class, () -> ConfigFile.read(path()));
    }
    @Test void customFormatsPersistAndShareIndependently() throws Exception {
        var d=PlayerPreferences.DEFAULT;
        var first=HudProfile.custom("Meu painel").withCanvas(260,140)
                .withBox(HudProfile.Element.TITLE,new HudProfile.Box(.2,.3,.6,.1,true))
                .withColor(HudProfile.Element.TITLE,false,0x172839);
        var profiles=d.hudProfiles().add(first);
        var saved=profiles.active();
        profiles=profiles.add(HudProfile.custom("Outro painel").withCanvas(105,55));
        var preferences=d.withProfiles(profiles);
        ConfigFile.write(path(),preferences);
        assertEquals(preferences,ConfigFile.read(path()));
        var exported=HudProfileJson.exportProfile(saved);
        var imported=HudProfileJson.importProfile(exported);
        assertNotEquals(saved.id(),imported.id());
        assertEquals(saved.canvas(),imported.canvas());
        assertEquals(saved.elements(),imported.elements());
        assertEquals(saved.colors(),imported.colors());
        assertEquals(saved,profiles.select(saved.id()).active());
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile(exported.replace("\"width\": 260","\"width\": \"bad\"")));
    }
    @Test void shortcutLabelsMigratePersistAndImport() throws Exception {
        var d=PlayerPreferences.DEFAULT;var e=HudProfile.Element.PLAY;
        var profile=d.profile().withShortcutLabel(e,false);
        var p=d.withProfile(profile).withShortcutLabels(false);
        ConfigFile.write(path(),p);
        var loaded=ConfigFile.read(path());
        assertEquals(p,loaded);assertFalse(loaded.shortcutLabelsEnabled());
        assertFalse(loaded.withShortcutLabels(true).showShortcutLabel(e));
        assertTrue(loaded.withShortcutLabels(true).showShortcutLabel(HudProfile.Element.NEXT));
        var json=HudProfileJson.exportProfile(profile);
        assertFalse(json.contains("shortcutLabelsEnabled"));
        var imported=HudProfileJson.importProfile(json);
        assertFalse(imported.shortcutLabel(e));assertTrue(imported.shortcutLabel(HudProfile.Element.NEXT));
        assertThrows(IllegalArgumentException.class,()->HudProfileJson.importProfile(json.replace("\"PLAY\"","\"COVER\"")));
        Files.writeString(path(),"{\"hudEnabled\":false}");
        assertTrue(ConfigFile.read(path()).shortcutLabelsEnabled());
    }
}
