package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/** A shared Minecraft-native overlay, with bounded work per frame and no network or disk calls. */
final class MiniPlayerPanel {
    private static final int BACKGROUND = 0xEC141A20;
    private static final int SURFACE = 0xFF283139;
    private static final int ACCENT = 0xFF65D6A4;
    private static final int MUTED = 0xFFBCC8CC;
    private static final int TEXT = 0xFFF5F7F8;
    private static final String[] BUTTONS = {"|<", ">", ">|", "-", "+", "L"};
    private final Trimmed title = new Trimmed(), artist = new Trimmed(), line = new Trimmed();

    void draw(GuiGraphics g, PanelLayout.Placement place, SpotifyService spotify, PlayerPreferences prefs,
              boolean interactive, boolean preview, int mouseX, int mouseY) {
        var geometry = place.template();
        var state = spotify.state();
        Font font = Minecraft.getInstance().font;
        int w = geometry.width(), h = geometry.height();
        long progressMs = spotify.framePositionMs();
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate((float) place.x(), (float) place.y());
            pose.scale((float) place.scale());
            g.fill(0, 0, w, h, BACKGROUND);
            g.fill(0, 0, w, 1, ACCENT);
            if (interactive) {
                g.fill(1, 1, w - 1, 13, SURFACE);
                g.fill(w / 2 - 12, 5, w / 2 + 12, 7, MUTED);
                g.fill(w / 2 - 12, 9, w / 2 + 12, 11, MUTED);
            } else {
                // Quiet visual status indicator; keyboard controls remain available during play.
                g.fill(8, 6, 12, 10, state.playing() ? ACCENT : MUTED);
                g.drawString(font, state.buffering() ? "Loading" : "Spotify", 17, 4, MUTED, false);
            }

            var cover = geometry.cover();
            Identifier texture = state.uri().isEmpty() ? null : CoverTextures.get(state.uri());
            g.fill(cover.x(), cover.y(), cover.x() + cover.w(), cover.y() + cover.h(), SURFACE);
            if (texture != null) {
                g.blit(texture, cover.x(), cover.y(), cover.x() + cover.w(), cover.y() + cover.h(), 0f, 1f, 0f, 1f);
            } else {
                g.drawCenteredString(font, "♪", cover.x() + cover.w() / 2, cover.y() + cover.h() / 2 - 4, MUTED);
            }

            String track = state.title().isBlank() ? (spotify.isConnected() ? "Nada tocando" : "Spotify desconectado") : state.title();
            String performer = state.artist().isBlank()
                    ? (preview ? "Prévia do miniplayer" : "Abra " + SpotifyKeys.Action.OPEN.mapping.getTranslatedKeyMessage().getString())
                    : state.artist();
            int textWidth = w - geometry.textX() - 8;
            g.drawString(font, title.fit(font, track, textWidth), geometry.textX(), geometry.titleY(), TEXT, false);
            g.drawString(font, artist.fit(font, performer, textWidth), geometry.textX(), geometry.artistY(), MUTED, false);

            double lx = place.localX(mouseX), ly = place.localY(mouseY);
            for (int i = 0; i < BUTTONS.length; i++) {
                var button = geometry.control(i);
                boolean hover = interactive && button.contains(lx, ly);
                int color = i == 1 && state.playing() || i == 5 && prefs.lyricsEnabled() ? ACCENT : TEXT;
                g.fill(button.x(), button.y(), button.x() + button.w() - 2, button.y() + button.h() - 2,
                        hover ? 0xFF47575D : SURFACE);
                String label = i == 1 && state.playing() ? "||" : BUTTONS[i];
                g.drawCenteredString(font, label, button.x() + (button.w() - 2) / 2, button.y() + 3, color);
            }

            String caption = prefs.lyricsEnabled() ? currentLine(spotify, state, progressMs) : "Volume: " + state.volume() + "%";
            if (caption.isBlank() && preview) caption = "Letra sincronizada";
            if (!caption.isBlank()) g.drawString(font, line.fit(font, caption, w - 16), 8, geometry.lyricY(), MUTED, false);

            var bar = geometry.progress();
            double fraction = state.durationMs() <= 0 ? 0 : Math.max(0, Math.min(1, (double) progressMs / state.durationMs()));
            g.fill(bar.x(), bar.y(), bar.x() + bar.w(), bar.y() + bar.h(), SURFACE);
            int filled = (int) Math.round(bar.w() * fraction);
            if (filled > 0) g.fill(bar.x(), bar.y(), bar.x() + filled, bar.y() + bar.h(), ACCENT);
        } finally {
            pose.popMatrix();
        }
    }

    private static String currentLine(SpotifyService spotify, PlaybackState state, long positionMs) {
        if (state.uri().isEmpty()) return "";
        Lyrics lyrics = spotify.lyrics();
        if (!state.uri().equals(lyrics.uri()) || lyrics.searching()) return "Buscando letra...";
        if (lyrics.failed()) return "Letra indisponível";
        if (lyrics.lines().isEmpty()) return "Sem letra sincronizada";
        int index = lyrics.indexAt(positionMs);
        return index < 0 ? "" : lyrics.lines().get(index).text();
    }

    /** Cache text fitting by font, content and width: no per-frame word wrapping. */
    private static final class Trimmed {
        private Font font;
        private String content = "", fitted = "";
        private int width = -1;
        String fit(Font f, String text, int w) {
            if (font != f || width != w || !content.equals(text)) {
                font = f;
                width = w;
                content = text;
                fitted = f.plainSubstrByWidth(text, Math.max(0, w));
            }
            return fitted;
        }
    }
}
