package com.saymuc.spotifymod.client;

/** Preferences are immutable snapshots, independent of Minecraft and Spotify credentials. */
record PlayerPreferences(String deviceName, Quality audioQuality, boolean hudEnabled,
                         boolean screenPlayerEnabled, boolean lyricsEnabled, Format format, Size size,
                         Position hudPosition, Position screenPosition, HudProfiles hudProfiles, boolean shortcutLabelsEnabled) {
    static final String DEFAULT_DEVICE = "Minecraft (Spotify Mod)";
    enum Quality { NORMAL, HIGH, VERY_HIGH }
    enum Format { COMPACT, WIDE, CARD, SIMPLE, CUSTOM }
    enum Size {
        SMALL(0.8), MEDIUM(1), LARGE(1.25);
        final double scale;
        Size(double scale) { this.scale = scale; }
    }

    /** Coordinates relative to the available travel area (not raw screen pixels). */
    record Position(double x, double y) {
        Position { x = fraction(x); y = fraction(y); }
        private static double fraction(double n) { return Double.isFinite(n) ? Math.max(0, Math.min(1, n)) : 0; }
    }

    static final PlayerPreferences DEFAULT = new PlayerPreferences(DEFAULT_DEVICE, Quality.NORMAL,
            true, true, true, Format.COMPACT, Size.SMALL, new Position(1, 0), new Position(0, 0));

    PlayerPreferences(String deviceName, Quality audioQuality, boolean hudEnabled, boolean screenPlayerEnabled,
                      boolean lyricsEnabled, Format format, Size size, Position hudPosition, Position screenPosition) {
        this(deviceName,audioQuality,hudEnabled,screenPlayerEnabled,lyricsEnabled,format,size,hudPosition,screenPosition,null,true);
    }

    PlayerPreferences {
        deviceName = cleanDeviceName(deviceName);
        if (audioQuality == null) audioQuality = Quality.NORMAL;
        if (format == null) format = Format.COMPACT;
        if (size == null) size = Size.SMALL;
        if (hudPosition == null) hudPosition = new Position(1, 0);
        // Migrate old independent menu position to the single HUD anchor.
        screenPosition = hudPosition;
        if (hudProfiles == null) hudProfiles = HudProfiles.defaults(format,size.scale);
        format = hudProfiles.active().format();
        double scale = hudProfiles.active().scale();
        size = scale < .9 ? Size.SMALL : scale < 1.125 ? Size.MEDIUM : Size.LARGE;
    }

    static String cleanDeviceName(String name) {
        if (name == null) return DEFAULT_DEVICE;
        String cleaned = name.codePoints().filter(c -> !Character.isISOControl(c))
                .limit(64).collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString().strip();
        return cleaned.isEmpty() ? DEFAULT_DEVICE : cleaned;
    }

    PlayerPreferences withDevice(String name, Quality quality) {
        return new PlayerPreferences(name, quality, hudEnabled, screenPlayerEnabled, lyricsEnabled, format, size, hudPosition, screenPosition, hudProfiles,shortcutLabelsEnabled);
    }
    PlayerPreferences withHud(boolean enabled) {
        return new PlayerPreferences(deviceName, audioQuality, enabled, screenPlayerEnabled, lyricsEnabled, format, size, hudPosition, screenPosition, hudProfiles,shortcutLabelsEnabled);
    }
    PlayerPreferences withScreenPlayer(boolean enabled) {
        return new PlayerPreferences(deviceName, audioQuality, hudEnabled, enabled, lyricsEnabled, format, size, hudPosition, screenPosition, hudProfiles,shortcutLabelsEnabled);
    }
    PlayerPreferences withLyrics(boolean enabled) {
        return new PlayerPreferences(deviceName, audioQuality, hudEnabled, screenPlayerEnabled, enabled, format, size, hudPosition, screenPosition, hudProfiles,shortcutLabelsEnabled);
    }
    PlayerPreferences withShortcutLabels(boolean enabled) {
        return new PlayerPreferences(deviceName,audioQuality,hudEnabled,screenPlayerEnabled,lyricsEnabled,format,size,hudPosition,screenPosition,hudProfiles,enabled);
    }
    boolean showShortcutLabel(HudProfile.Element element){return shortcutLabelsEnabled&&profile().shortcutLabel(element);}
    PlayerPreferences withAppearance(Format nextFormat, Size nextSize) {
        return withProfiles(hudProfiles.replace(hudProfiles.active().withFormat(nextFormat,nextSize.scale)));
    }
    HudProfile profile() { return hudProfiles.active(); }
    PlayerPreferences withProfiles(HudProfiles profiles) {
        return new PlayerPreferences(deviceName,audioQuality,hudEnabled,screenPlayerEnabled,lyricsEnabled,format,size,hudPosition,screenPosition,profiles,shortcutLabelsEnabled);
    }
    PlayerPreferences withProfile(HudProfile profile) { return withProfiles(hudProfiles.replace(profile)); }
    PlayerPreferences withPosition(boolean hud, Position position) {
        return new PlayerPreferences(deviceName, audioQuality, hudEnabled, screenPlayerEnabled, lyricsEnabled, format, size,
                position, position, hudProfiles,shortcutLabelsEnabled);
    }
}
