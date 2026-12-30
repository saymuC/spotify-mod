package com.saymuc.spotifymod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.saymuc.spotifymod.SpotifyMod;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** Minecraft owns binding persistence (options.txt); both settings screens edit the same objects. */
public final class SpotifyKeys {
    enum Action {
        OPEN("open", GLFW.GLFW_KEY_O),
        MINI("mini", GLFW.GLFW_KEY_M),
        EDIT("edit_hud", GLFW.GLFW_KEY_KP_ENTER),
        NEXT("next", GLFW.GLFW_KEY_KP_6),
        PREVIOUS("previous", GLFW.GLFW_KEY_KP_4),
        TOGGLE("toggle", GLFW.GLFW_KEY_KP_5),
        SHUFFLE("shuffle", GLFW.GLFW_KEY_KP_8),
        VOLUME_UP("volume_up", GLFW.GLFW_KEY_KP_ADD),
        VOLUME_DOWN("volume_down", GLFW.GLFW_KEY_KP_SUBTRACT),
        LYRICS("lyrics", GLFW.GLFW_KEY_KP_DECIMAL),
        ROOMS("rooms", GLFW.GLFW_KEY_F7);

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
                execute(action,client,spotify,prefs);
            }
        }
    }

    private static void execute(Action action,Minecraft client,SpotifyService spotify,PreferencesStore prefs) {
        switch(action) {
            case OPEN -> client.setScreen(SharedMusicPlayerScreen.forWorld());
            case ROOMS -> PartyClient.get().open(null);
            case MINI -> {if(spotify.playerMenusAllowed())prefs.update(p -> p.withHud(!p.hudEnabled()));}
            case EDIT -> {if(spotify.playerMenusAllowed())client.setScreen(new HudEditorScreen(null));}
            default -> transport(action,spotify,prefs);
        }
    }

    /** Raw GLFW input is independent of vanilla's one-mapping-per-key click table.
     * PRESS (not REPEAT) handles fast taps and shifted punctuation by physical key. */
    public static boolean gameplayKey(Minecraft client,int glfwAction,KeyEvent event) {
        if(client.player==null||client.level==null)return false;
        if(client.screen!=null) {
            return glfwAction==GLFW.GLFW_REPEAT&&(((client.screen instanceof SpotifyScreen||client.screen instanceof SharedMusicPlayerScreen)&&Action.OPEN.mapping.matches(event))
                    ||((client.screen instanceof SpotifyScreen||client.screen instanceof SharedMusicPlayerScreen||client.screen instanceof MusicRoomsScreen||client.screen instanceof ClassicMusicRoomsScreen)&&Action.ROOMS.mapping.matches(event)))&&!(client.screen.getFocused() instanceof EditBox)&&!(client.screen instanceof com.saymuc.spotifymod.ui.platform.FabricUiHost sui&&sui.typing());
        }
        Action matched=actionFor(event,Action.values());
        if(matched==null)return false;
        if(glfwAction==GLFW.GLFW_PRESS)execute(matched,client,SpotifyModClient.spotify(),SpotifyModClient.preferences());
        return true;
    }

    static Action actionFor(KeyEvent event,Action[] actions) {
        for(Action a:actions)if(a.mapping!=null&&!a.mapping.isUnbound()&&a.mapping.matches(event))return a;
        // The original keypad defaults also accept the ordinary punctuation keys. An
        // explicit rebind disables this alias; an exact binding always takes precedence.
        for(Action a:actions)if(a.mapping!=null&&!a.mapping.isUnbound()
                &&KeyBindingHelper.getBoundKeyOf(a.mapping).equals(a.mapping.getDefaultKey())
                &&alias(a,event.key())) {
            for(Action other:Action.values())if(other!=a&&other.mapping!=null&&other.mapping.matches(event))return null;
            return a;
        }
        return null;
    }
    private static boolean alias(Action a,int key) {
        return switch(a) {
            case VOLUME_UP -> key==GLFW.GLFW_KEY_EQUAL;
            case VOLUME_DOWN -> key==GLFW.GLFW_KEY_MINUS;
            case LYRICS -> key==GLFW.GLFW_KEY_PERIOD;
            default -> false;
        };
    }

    private static void transport(Action action,SpotifyService spotify,PreferencesStore prefs) {
        if(!spotify.playerMenusAllowed())return;
        switch(action) {
            case NEXT -> spotify.next();
            case PREVIOUS -> spotify.previous();
            case TOGGLE -> spotify.togglePlayback();
            case SHUFFLE -> spotify.toggleShuffle(null);
            case VOLUME_UP -> spotify.adjustVolume(true);
            case VOLUME_DOWN -> spotify.adjustVolume(false);
            case LYRICS -> prefs.update(p -> p.withLyrics(!p.lyricsEnabled()));
            default -> { }
        }
    }

    private static final Action[] TRANSPORT={Action.NEXT,Action.PREVIOUS,Action.TOGGLE,Action.SHUFFLE,Action.VOLUME_UP,Action.VOLUME_DOWN,Action.LYRICS};
    /** Screens do not feed vanilla's gameplay click queue. Handle only non-conflicting
     * transport bindings, and never intercept text editing or vanilla inventory controls. */
    static void registerScreenTransport(Minecraft client,Screen screen,SpotifyService spotify,PreferencesStore prefs,BooleanSupplier enabled) {
        var held=EnumSet.noneOf(Action.class);
        ScreenKeyboardEvents.allowKeyPress(screen).register((s,event)->{
            if(!enabled.getAsBoolean()||s.getFocused() instanceof EditBox||s instanceof com.saymuc.spotifymod.ui.platform.FabricUiHost sui&&sui.typing())return true;
            Action action=actionFor(event,TRANSPORT);
            if(action!=null&&(s instanceof SpotifyScreen||s instanceof SharedMusicPlayerScreen||s instanceof net.minecraft.client.gui.screens.PauseScreen||!screenConflict(client,action,event))) {
                if(held.add(action))transport(action,spotify,prefs);
                return false;
            }
            return true;
        });
        ScreenKeyboardEvents.allowKeyRelease(screen).register((s,event)->{
            Action action=actionFor(event,TRANSPORT);if(action!=null)held.remove(action);
            return true;
        });
    }

    private static boolean screenConflict(Minecraft client,Action action,KeyEvent event) {
        for(KeyMapping other:client.options.keyMappings)
            if(other!=action.mapping&&other.matches(event))return true;
        return false;
    }

    static String shortLabel(Action action) {
        if(action.mapping==null||action.mapping.isUnbound()) return "—";
        String key=action.mapping.saveString();
        if(key.startsWith("key.keyboard.keypad.")) {
            String suffix=key.substring("key.keyboard.keypad.".length());
            return switch(suffix) { case "add"->"+";case "subtract"->"-";case "decimal"->".";case "divide"->"/";case "multiply"->"*";case "equal"->"=";case "enter"->"↵";default->suffix; };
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
