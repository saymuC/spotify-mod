package com.saymuc.spotifymod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.saymuc.spotifymod.SpotifyMod;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Minecraft owns binding persistence (options.txt); both settings screens edit the same objects. */
final class SpotifyKeys {
    enum Action {
        OPEN("open", GLFW.GLFW_KEY_O),
        MINI("mini", GLFW.GLFW_KEY_M),
        EDIT("edit_hud", GLFW.GLFW_KEY_KP_ENTER),
        NEXT("next", GLFW.GLFW_KEY_KP_6),
        PREVIOUS("previous", GLFW.GLFW_KEY_KP_4),
        TOGGLE("toggle", GLFW.GLFW_KEY_KP_5),
        VOLUME_UP("volume_up", GLFW.GLFW_KEY_KP_ADD),
        VOLUME_DOWN("volume_down", GLFW.GLFW_KEY_KP_SUBTRACT),
        LYRICS("lyrics", GLFW.GLFW_KEY_KP_DECIMAL);

        final String id;
        final int defaultKey;
        KeyMapping mapping;
        final KeyPressPolicy pressPolicy = new KeyPressPolicy();
        Action(String id, int defaultKey) { this.id = "key.spotify-mod." + id; this.defaultKey = defaultKey; }
    }

    static void register() {
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(SpotifyMod.MOD_ID, "spotify"));
        for (Action action : Action.values())
            action.mapping = KeyBindingHelper.registerKeyBinding(new KeyMapping(action.id,
                    InputConstants.Type.KEYSYM, action.defaultKey, category));
    }

    static void tick(Minecraft client, SpotifyService spotify, PreferencesStore prefs) {
        // Never let gameplay shortcuts trigger while typing in a screen, or after a screen closes.
        boolean active = client.player != null && client.level != null && client.screen == null;
        for (Action action : Action.values()) {
            int clicks = 0;
            while (action.mapping.consumeClick()) clicks++;
            boolean down = action.mapping.isDown();
            // Ignore repeat events from a held key, but preserve two quick taps within one tick.
            int presses = action.pressPolicy.presses(clicks, down, active);
            for (int i = 0; i < presses && client.screen == null; i++) {
                switch (action) {
                    case OPEN -> client.setScreen(SpotifyScreen.forWorld());
                    case MINI -> prefs.update(p -> p.withHud(!p.hudEnabled()));
                    case EDIT -> client.setScreen(new HudEditorScreen(null));
                    default -> transport(action,spotify,prefs);
                }
            }
        }
    }

    private static void transport(Action action,SpotifyService spotify,PreferencesStore prefs) {
        switch(action) {
            case NEXT -> spotify.next();
            case PREVIOUS -> spotify.previous();
            case TOGGLE -> spotify.togglePlayback();
            case VOLUME_UP -> spotify.adjustVolume(true);
            case VOLUME_DOWN -> spotify.adjustVolume(false);
            case LYRICS -> prefs.update(p -> p.withLyrics(!p.lyricsEnabled()));
            default -> { }
        }
    }

    private static final Action[] TRANSPORT={Action.NEXT,Action.PREVIOUS,Action.TOGGLE,Action.VOLUME_UP,Action.VOLUME_DOWN,Action.LYRICS};
    /** Screens do not feed vanilla's gameplay click queue. Handle only non-conflicting
     * transport bindings, and never intercept text editing or vanilla inventory controls. */
    static void registerScreenTransport(Minecraft client,Screen screen,SpotifyService spotify,PreferencesStore prefs,BooleanSupplier enabled) {
        var held=EnumSet.noneOf(Action.class);
        ScreenKeyboardEvents.allowKeyPress(screen).register((s,event)->{
            if(!enabled.getAsBoolean()||s.getFocused() instanceof EditBox)return true;
            for(Action action:TRANSPORT) {
                if(!action.mapping.isUnbound()&&action.mapping.matches(event)&&!conflict(client,action)) {
                    if(held.add(action))transport(action,spotify,prefs);
                    return false;
                }
            }
            return true;
        });
        ScreenKeyboardEvents.allowKeyRelease(screen).register((s,event)->{
            for(Action action:TRANSPORT)if(action.mapping.matches(event))held.remove(action);
            return true;
        });
    }

    static String shortLabel(Action action) {
        if(action.mapping==null||action.mapping.isUnbound()) return "—";
        String key=action.mapping.saveString();
        if(key.startsWith("key.keyboard.keypad.")) {
            String suffix=key.substring("key.keyboard.keypad.".length());
            return "N"+switch(suffix) { case "add"->"+";case "subtract"->"-";case "decimal"->".";case "enter"->"↵";default->suffix; };
        }
        if(key.startsWith("key.mouse.")) return "M"+key.substring("key.mouse.".length());
        return action.mapping.getTranslatedKeyMessage().getString();
    }

    static void rebind(Minecraft client, Action action, InputConstants.Key key) {
        action.mapping.setKey(key);
        KeyMapping.resetMapping();
        client.options.save();
        action.pressPolicy.reset();
    }

    static boolean conflict(Minecraft client, Action action) {
        if (action.mapping.isUnbound()) return false;
        for (KeyMapping other : client.options.keyMappings)
            if (other != action.mapping && action.mapping.same(other)) return true;
        return false;
    }
}
