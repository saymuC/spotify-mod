package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.SpotifyMod;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.resources.Identifier;

/** Fabric HUD / screen lifecycle integration; vanilla owns all input outside our panel. */
final class MiniPlayers {
    private static final MiniPlayerPanel HUD = new MiniPlayerPanel();
    private static final MiniPlayerPanel SCREEN = new MiniPlayerPanel();

    static void register(SpotifyService spotify, PreferencesStore store) {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(SpotifyMod.MOD_ID, "now_playing"), (graphics, tick) -> {
                    Minecraft client = Minecraft.getInstance();
                    PlayerPreferences prefs = store.get();
                    if (!hudVisible(client, spotify, prefs)) return;
                    var place = PanelLayout.place(prefs.format(), prefs.size(), prefs.hudPosition(),
                            graphics.guiWidth(), graphics.guiHeight());
                    HUD.draw(graphics, place, spotify, prefs, false, false, -1, -1);
                });

        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            boolean editor = screen instanceof HudEditorScreen;
            if (!editor && !worldScreen(client, screen)) return;
            PanelPointer pointer = new PanelPointer();
            ScreenEvents.afterRender(screen).register((s, graphics, mx, my, delta) -> {
                if (!visible(client, s, spotify, store.get())) return;
                var prefs = store.get();
                // Separates layering from vanilla inventory drawing, including tooltips.
                graphics.nextStratum();
                SCREEN.draw(graphics, place(prefs, editor, pointer, s), spotify, prefs, true, editor, mx, my);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (!visible(client, s, spotify, store.get())) return true;
                // Overlay presses are never forwarded into slots or the outside-inventory drop area.
                // When carrying an item, keep the grip draggable but disable transport controls.
                boolean carrying = s instanceof AbstractContainerScreen<?> container && !container.getMenu().getCarried().isEmpty();
                var prefs = store.get();
                var placement = place(prefs, editor, pointer, s);
                if (!pointer.press(placement, event.x(), event.y(), event.button(), position(prefs, editor))) return true;
                if (event.button() == 0 && !carrying) perform(placement, event.x(), event.y(), spotify, store);
                return false;
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) ->
                    !pointer.drag(place(store.get(), editor, pointer, s), event.x(), event.y(), event.button()));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                var release = pointer.release(event.button());
                if (release.position() != null) store.update(p -> p.withPosition(editor, release.position()));
                return !release.consumed();
            });
            // Preserve the position if another screen closes during a drag.
            ScreenEvents.remove(screen).register(s -> {
                var release = pointer.release(0);
                if (release.position() != null) store.update(p -> p.withPosition(editor, release.position()));
            });
        });
    }

    private static void perform(PanelLayout.Placement place, double x, double y,
                                SpotifyService spotify, PreferencesStore store) {
        switch (place.action(x, y)) {
            case PREVIOUS -> spotify.previous();
            case TOGGLE -> spotify.togglePlayback();
            case NEXT -> spotify.next();
            case VOLUME_DOWN -> spotify.adjustVolume(false);
            case VOLUME_UP -> spotify.adjustVolume(true);
            case LYRICS -> store.update(p -> p.withLyrics(!p.lyricsEnabled()));
            case SEEK -> spotify.seek((long) (place.seekFraction(x) * spotify.state().durationMs()));
            default -> { }
        }
    }

    static boolean needsCover(Minecraft client, SpotifyService spotify, PlayerPreferences prefs) {
        return client.screen instanceof SpotifyScreen || hudVisible(client, spotify, prefs)
                || client.screen != null && visible(client, client.screen, spotify, prefs);
    }

    static boolean needsLyrics(Minecraft client, SpotifyService spotify, PlayerPreferences prefs) {
        return client.screen instanceof SpotifyScreen || prefs.lyricsEnabled() && needsCover(client, spotify, prefs);
    }

    private static boolean hudVisible(Minecraft client, SpotifyService spotify, PlayerPreferences prefs) {
        return prefs.hudEnabled() && client.level != null && client.screen == null
                && !spotify.state().uri().isEmpty();
    }

    private static boolean visible(Minecraft client, Screen screen, SpotifyService spotify, PlayerPreferences prefs) {
        if (screen instanceof HudEditorScreen) return client.level != null;
        return prefs.screenPlayerEnabled() && worldScreen(client, screen)
                && (spotify.isConnected() || !spotify.state().uri().isEmpty());
    }

    /** World interaction UIs, including compatible modded container screens, not chat or settings menus. */
    private static boolean worldScreen(Minecraft client, Screen screen) {
        return client.level != null && !(screen instanceof ChatScreen)
                && !(screen instanceof SpotifyScreen) && !(screen instanceof SpotifySettingsScreen)
                && !(screen instanceof SpotifyKeybindScreen) && !(screen instanceof SpotifyLoginScreen)
                && (screen.isInGameUi() || screen instanceof AbstractContainerScreen<?>
                || screen instanceof AbstractSignEditScreen || screen instanceof BookEditScreen || screen instanceof BookViewScreen);
    }

    private static PlayerPreferences.Position position(PlayerPreferences prefs, boolean editor) {
        return editor ? prefs.hudPosition() : prefs.screenPosition();
    }

    private static PanelLayout.Placement place(PlayerPreferences prefs, boolean editor, PanelPointer pointer, Screen s) {
        return PanelLayout.place(prefs.format(), prefs.size(), pointer.preview(position(prefs, editor)), s.width, s.height);
    }
}
