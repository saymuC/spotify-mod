package com.saymuc.spotifymod.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

/** Runs in an actual Minecraft client/world, with a synthetic local track (no Spotify account/network). */
@SuppressWarnings("UnstableApiUsage")
public final class MiniPlayerClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        var store = SpotifyModClient.preferences();
        var original = store.get();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            context.getInput().resizeWindow(1280, 720);
            context.waitTicks(5);
            world.getClientWorld().waitForChunksRender();
            // Avoid external lyrics or auth calls; this is a deterministic local UI/input fixture.
            context.runOnClient(client -> {
                store.update(p -> PlayerPreferences.DEFAULT.withLyrics(false));
                check(Arrays.stream(client.options.keyMappings).anyMatch(k -> k == SpotifyKeys.Action.OPEN.mapping),
                        "Missing native Spotify key mapping");
            });

            context.getInput().pressKey(SpotifyKeys.Action.OPEN.mapping);
            context.waitForScreen(SpotifyScreen.class);
            context.takeScreenshot("spotify-full-screen");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);

            // Edit the actual mapping via a real click + key press in the dedicated UI.
            context.setScreen(() -> new SpotifyKeybindScreen(null));
            context.waitForScreen(SpotifyKeybindScreen.class);
            double[] button = context.computeOnClient(client -> {
                Button first = client.screen.children().stream().filter(Button.class::isInstance)
                        .map(Button.class::cast).findFirst().orElseThrow();
                return new double[]{first.getX() + first.getWidth() / 2.0, first.getY() + first.getHeight() / 2.0};
            });
            cursor(context, button[0], button[1]);
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            context.getInput().pressKey(GLFW.GLFW_KEY_K);
            context.runOnClient(client -> check(KeyBindingHelper.getBoundKeyOf(SpotifyKeys.Action.OPEN.mapping)
                    .equals(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K)), "Mod UI did not change native mapping"));
            // Change the mapping in the reverse direction the same way vanilla Controls does.
            context.runOnClient(client -> {
                SpotifyKeys.Action.OPEN.mapping.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_O));
                KeyMapping.resetMapping();
                client.options.save();
            });
            context.setScreen(() -> new SpotifyKeybindScreen(null));
            context.runOnClient(client -> {
                Button first = client.screen.children().stream().filter(Button.class::isInstance)
                        .map(Button.class::cast).findFirst().orElseThrow();
                check(first.getMessage().getString().equals(SpotifyKeys.Action.OPEN.mapping.getTranslatedKeyMessage().getString()),
                        "Native change not reflected in Spotify editor");
            });
            context.takeScreenshot("spotify-keybindings");
            context.setScreen(() -> null);
            context.waitForScreen(null);
            context.runOnClient(client -> installFixture());

            context.getInput().pressKey(SpotifyKeys.Action.MINI.mapping);
            check(!store.get().hudEnabled(), "HUD key did not turn off HUD");
            context.getInput().pressKey(SpotifyKeys.Action.MINI.mapping);
            check(store.get().hudEnabled(), "HUD key did not restore HUD");

            // Real render lifecycle through all nine format/size combinations.
            for (var format : PlayerPreferences.Format.values()) for (var size : PlayerPreferences.Size.values()) {
                context.runOnClient(client -> store.update(p -> p.withAppearance(format, size)));
                context.waitTicks(2);
            }
            context.takeScreenshot("spotify-hud-card-large");
            context.runOnClient(client -> store.update(p -> p.withAppearance(PlayerPreferences.Format.WIDE, PlayerPreferences.Size.MEDIUM)));

            context.getInput().pressKey(SpotifyKeys.Action.EDIT.mapping);
            context.waitForScreen(HudEditorScreen.class);
            dragPanel(context, true, .12, .72);
            context.takeScreenshot("spotify-hud-position");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);

            // Inventory is a real world-interaction screen, not a custom stand-in.
            context.getInput().pressKey(options -> options.keyInventory);
            context.waitFor(client -> client.screen instanceof AbstractContainerScreen<?>, 120);
            dragPanel(context, false, .72, .68);
            context.takeScreenshot("spotify-inventory-miniplayer");
            context.getInput().resizeWindow(854, 480);
            context.waitTicks(5);
            dragPanel(context, false, .2, .2);
            context.takeScreenshot("spotify-inventory-resized");
            context.setScreen(() -> null);
        } finally {
            context.runOnClient(client -> {
                clearFixture();
                store.update(p -> original);
                SpotifyKeys.rebind(client, SpotifyKeys.Action.OPEN, SpotifyKeys.Action.OPEN.mapping.getDefaultKey());
            });
        }
    }

    private static void dragPanel(ClientGameTestContext context, boolean hud, double x, double y) {
        var store = SpotifyModClient.preferences();
        var before = store.get();
        var initial = hud ? before.hudPosition() : before.screenPosition();
        PanelLayout.Placement panel = context.computeOnClient(client -> PanelLayout.place(before.format(), before.size(),
                initial, client.screen.width, client.screen.height));
        check(panel.travelX() > 0 && panel.travelY() > 0, "Fixture viewport too small for drag test");
        double gripX = panel.template().width() / 2.0 * panel.scale(), gripY = 6 * panel.scale();
        cursor(context, panel.x() + gripX, panel.y() + gripY);
        context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTick();
        cursor(context, panel.marginX() + panel.travelX() * x + gripX,
                panel.marginY() + panel.travelY() * y + gripY);
        context.waitTicks(3);
        context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTick();
        var saved = hud ? store.get().hudPosition() : store.get().screenPosition();
        check(Math.abs(saved.x() - x) < .08 && Math.abs(saved.y() - y) < .08,
                "Real pointer drag did not persist expected position: " + saved + " vs " + x + "," + y);
        check(hud ? before.screenPosition().equals(store.get().screenPosition())
                : before.hudPosition().equals(store.get().hudPosition()), "Drag changed the other panel's position");
    }

    private static void cursor(ClientGameTestContext context, double x, double y) {
        double[] raw = context.computeOnClient(client -> new double[]{
                x * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
                y * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()});
        context.getInput().setCursorPos(raw[0], raw[1]);
        context.waitTick();
    }

    private static void installFixture() {
        state().set(PlaybackState.EMPTY.withTrack("spotify:track:fixture", "Fixture track", "Offline artist",
                "Test album", 180000, "").withPosition(42000).withPlaying(true).withVolume(35));
    }

    private static void clearFixture() { state().set(PlaybackState.EMPTY); }

    @SuppressWarnings("unchecked")
    private static AtomicReference<PlaybackState> state() {
        try {
            // Test-only injection, so production code has no test backdoor and no credentials.
            var field = SpotifyService.class.getDeclaredField("state");
            field.setAccessible(true);
            return (AtomicReference<PlaybackState>) field.get(SpotifyModClient.spotify());
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
