package com.saymuc.spotifymod.client;

/** Preferences are immutable snapshots, independent of Minecraft and Spotify credentials. */
record PlayerPreferences(String deviceName, Quality audioQuality, boolean hudEnabled,
                         boolean screenPlayerEnabled, boolean lyricsEnabled, Format format, Size size,
                         Position hudPosition, Position screenPosition) {
    static final String DEFAULT_DEVICE = "Minecraft (Spotify Mod)";
    enum Quality { NORMAL, HIGH, VERY_HIGH }
    enum Format { COMPACT, WIDE, CARD }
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

    PlayerPreferences {
        deviceName = cleanDeviceName(deviceName);
        if (audioQuality == null) audioQuality = Quality.NORMAL;
        if (format == null) format = Format.COMPACT;
        if (size == null) size = Size.SMALL;
        if (hudPosition == null) hudPosition = new Position(1, 0);
        if (screenPosition == null) screenPosition = new Position(0, 0);
    }

    static String cleanDeviceName(String name) {
        if (name == null) return DEFAULT_DEVICE;
        String cleaned = name.codePoints().filter(c -> !Character.isISOControl(c))
                .limit(64).collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString().strip();
        return cleaned.isEmpty() ? DEFAULT_DEVICE : cleaned;
    }

    PlayerPreferences withDevice(String name, Quality quality) {
        return new PlayerPreferences(name, quality, hudEnabled, screenPlayerEnabled, lyricsEnabled, format, size, hudPosition, screenPosition);
    }
    PlayerPreferences withHud(boolean enabled) {
        return new PlayerPreferences(deviceName, audioQuality, enabled, screenPlayerEnabled, lyricsEnabled, format, size, hudPosition, screenPosition);
    }
    PlayerPreferences withScreenPlayer(boolean enabled) {
        return new PlayerPreferences(deviceName, audioQuality, hudEnabled, enabled, lyricsEnabled, format, size, hudPosition, screenPosition);
    }
    PlayerPreferences withLyrics(boolean enabled) {
        return new PlayerPreferences(deviceName, audioQuality, hudEnabled, screenPlayerEnabled, enabled, format, size, hudPosition, screenPosition);
    }
    PlayerPreferences withAppearance(Format nextFormat, Size nextSize) {
        return new PlayerPreferences(deviceName, audioQuality, hudEnabled, screenPlayerEnabled, lyricsEnabled, nextFormat, nextSize, hudPosition, screenPosition);
    }
    PlayerPreferences withPosition(boolean hud, Position position) {
        return new PlayerPreferences(deviceName, audioQuality, hudEnabled, screenPlayerEnabled, lyricsEnabled, format, size,
                hud ? position : hudPosition, hud ? screenPosition : position);
    }
}
