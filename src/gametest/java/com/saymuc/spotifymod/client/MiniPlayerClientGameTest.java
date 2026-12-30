package com.saymuc.spotifymod.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import java.util.concurrent.atomic.AtomicReference;

/** Runs in an actual Minecraft client/world, with a synthetic local track (no Spotify account/network). */
@SuppressWarnings("UnstableApiUsage")
public final class MiniPlayerClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        System.setProperty("spotify.update.offline","true");
        var store = SpotifyModClient.preferences();
        var original = store.get();
        // A small render distance makes the flat CI world deterministic on slower software GL runners.
        context.runOnClient(client -> {
            client.options.renderDistance().set(2);
            client.options.simulationDistance().set(5);
        });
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

            testSharedUi(context);
            context.runOnClient(client->{client.getToastManager().clear();client.setScreen(new MusicUpdatesScreen(null));});
            context.waitForScreen(MusicUpdatesScreen.class);
            clickButton(context,"Testar aviso");
            context.runOnClient(client->check(client.getToastManager().getToast(net.minecraft.client.gui.components.toasts.SystemToast.class,
                net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION)!=null,"Update test notice missing"));
            context.takeScreenshot("spotify-updates");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitForScreen(null);
            context.runOnClient(client->client.getToastManager().clear());
            context.runOnClient(client->{
                var notices=(ConnectionFeedback)field("connectionFeedback");
                var generation=((java.util.concurrent.atomic.AtomicLong)field("worldGeneration")).get();
                client.getToastManager().clear();
                notices.publish(generation,ConnectionFeedback.Event.CONNECTING,System.nanoTime());
                SpotifyModClient.showConnectionNotice(client);
                var toast=client.getToastManager().getToast(net.minecraft.client.gui.components.toasts.SystemToast.class,
                        net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION);
                check(toast!=null,"Connection notice did not reach the Minecraft toast manager");
            });
            context.waitTicks(6);context.takeScreenshot("spotify-connecting-notice");
            context.runOnClient(client->{
                var notices=(ConnectionFeedback)field("connectionFeedback");
                notices.reset(((java.util.concurrent.atomic.AtomicLong)field("worldGeneration")).get());
                client.getToastManager().clear();
            });

            context.getInput().pressKey(SpotifyKeys.Action.OPEN.mapping);
            context.waitForScreen(SpotifyScreen.class);
            context.takeScreenshot("spotify-full-screen");
            var cached = context.computeOnClient(client -> client.screen);
            // Synthetic search data: the actual cached Minecraft screen must retain both query
            // and results across closing, without a Spotify account or remote search.
            var fixtureResults=List.of(new SearchItem("spotify:track:fixture","Fixture search result","Artist",""));
            context.runOnClient(client->{
                screenField(cached,"searchText","Remember me");
                screenField(cached,"results",fixtureResults);
            });
            context.getInput().pressKey(SpotifyKeys.Action.OPEN.mapping);
            context.waitForScreen(null);
            context.getInput().pressKey(SpotifyKeys.Action.OPEN.mapping);
            context.waitForScreen(SpotifyScreen.class);
            context.runOnClient(client -> {
                check(client.screen == cached, "Opening again discarded the session UI");
                check(screenField(cached,"searchText",null).equals("Remember me")&&screenField(cached,"results",null).equals(fixtureResults),
                        "Search query/results were discarded");
            });
            clickButton(context, "X");
            context.waitForScreen(null);
            // Same reset hook as world disconnect/join.
            context.runOnClient(client->SpotifyScreen.resetWorld());
            context.getInput().pressKey(SpotifyKeys.Action.OPEN.mapping);
            context.waitForScreen(SpotifyScreen.class);
            context.runOnClient(client->check(client.screen!=cached&&screenField(client.screen,"searchText",null).equals(""),
                    "World reset retained old search state"));
            context.runOnClient(client->state().set(PlaybackState.EMPTY.withUri(URI)));
            clickButton(context, "Configurações");
            context.waitForScreen(SpotifySettingsScreen.class);

            // Exercise the actual settings input and button before navigating to the binding editor.
            double[] edit = context.computeOnClient(client -> {
                EditBox box = client.screen.children().stream().filter(EditBox.class::isInstance)
                        .map(EditBox.class::cast).findFirst().orElseThrow();
                return new double[]{box.getX() + box.getWidth() / 2.0, box.getY() + box.getHeight() / 2.0};
            });
            cursor(context, edit[0], edit[1]);
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            // Select the existing text via vanilla's EditBox instead of assuming the
            // synthetic GLFW modifier flags match the host OS. Typing still goes through
            // Minecraft's real character input and widget event path.
            context.runOnClient(client -> {
                EditBox box = client.screen.children().stream().filter(EditBox.class::isInstance)
                        .map(EditBox.class::cast).findFirst().orElseThrow();
                check(box.isFocused(), "Device edit did not get mouse focus");
                box.moveCursorToEnd(false);
                box.setHighlightPos(0);
            });
            context.getInput().typeChars("Fixture device");
            context.runOnClient(client -> {
                EditBox box = client.screen.children().stream().filter(EditBox.class::isInstance)
                        .map(EditBox.class::cast).findFirst().orElseThrow();
                check(box.getValue().equals("Fixture device"), "Character input did not replace the selected device name: " + box.getValue());
            });
            clickButton(context, "Qualidade: Normal");
            check(store.get().audioQuality() == PlayerPreferences.Quality.HIGH, "Quality button did not update preference");
            check(store.get().deviceName().equals("Fixture device"), "Device edit did not update preference: " + store.get().deviceName());
            clickButton(context,"Rótulos das teclas: Sim");
            check(!store.get().shortcutLabelsEnabled(),"Global label switch did not hide labels");
            clickButton(context,"Rótulos das teclas: Não");
            check(store.get().shortcutLabelsEnabled(),"Global label switch did not restore labels");
            context.takeScreenshot("spotify-settings");

            // Edit the actual mapping via a real click + key press in the dedicated UI.
            clickButton(context, "Atalhos / teclas");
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
            context.runOnClient(client->{
                SpotifyKeys.rebind(client,SpotifyKeys.Action.VOLUME_UP,InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_V));
                check(SpotifyKeys.shortLabel(SpotifyKeys.Action.VOLUME_UP).equals("V"),"HUD label did not reflect rebind");
                SpotifyKeys.rebind(client,SpotifyKeys.Action.VOLUME_UP,SpotifyKeys.Action.VOLUME_UP.mapping.getDefaultKey());
                check(SpotifyKeys.shortLabel(SpotifyKeys.Action.VOLUME_UP).equals("+"),"HUD label did not restore");
                check(SpotifyKeys.shortLabel(SpotifyKeys.Action.VOLUME_DOWN).equals("-"),"Keypad minus has unwanted prefix");
                check(SpotifyKeys.shortLabel(SpotifyKeys.Action.LYRICS).equals("."),"Keypad decimal has unwanted prefix");
            });
            context.takeScreenshot("spotify-keybindings");
            context.setScreen(() -> null);
            context.waitForScreen(null);
            context.runOnClient(client -> {
                installFixture();
                store.update(p -> p.withLyrics(true));
            });
            // Verify default volume aliases and shifted plus select the actual volume actions.
            context.runOnClient(client->{
                var actions=SpotifyKeys.Action.values();
                check(SpotifyKeys.actionFor(new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_MINUS,0,0),actions)==SpotifyKeys.Action.VOLUME_DOWN,"Minus did not route to volume down");
                check(SpotifyKeys.actionFor(new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_EQUAL,0,GLFW.GLFW_MOD_SHIFT),actions)==SpotifyKeys.Action.VOLUME_UP,"Plus did not route to volume up");
                check(SpotifyKeys.actionFor(new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_KP_ADD,0,0),actions)==SpotifyKeys.Action.VOLUME_UP,"Keypad plus failed");
            });
            // Real GLFW punctuation events in the game, including shifted plus's physical '=' key.
            for(int key:new int[]{GLFW.GLFW_KEY_MINUS,GLFW.GLFW_KEY_EQUAL,GLFW.GLFW_KEY_PERIOD,
                    GLFW.GLFW_KEY_COMMA,GLFW.GLFW_KEY_SLASH,GLFW.GLFW_KEY_SEMICOLON}) {
                context.runOnClient(client->SpotifyKeys.rebind(client,SpotifyKeys.Action.LYRICS,InputConstants.Type.KEYSYM.getOrCreate(key)));
                boolean before=store.get().lyricsEnabled();
                context.getInput().pressKey(key);
                check(store.get().lyricsEnabled()!=before,"Punctuation key failed: "+key);
            }
            context.runOnClient(client->SpotifyKeys.rebind(client,SpotifyKeys.Action.LYRICS,SpotifyKeys.Action.LYRICS.mapping.getDefaultKey()));
            boolean beforeAlias=store.get().lyricsEnabled();
            context.getInput().pressKey(GLFW.GLFW_KEY_PERIOD);
            check(store.get().lyricsEnabled()!=beforeAlias,"Ordinary period alias failed");
            context.getInput().pressKey(GLFW.GLFW_KEY_KP_DECIMAL);
            check(store.get().lyricsEnabled()==beforeAlias,"Keypad decimal failed");
            context.runOnClient(client->store.update(p->p.withLyrics(true)));

            // Render both active and inactive real list rows using the local playback fixture.
            context.getInput().pressKey(SpotifyKeys.Action.OPEN.mapping);
            context.waitForScreen(SpotifyScreen.class);
            context.runOnClient(client->{
                screenField(client.screen,"results",List.of(new SearchItem(URI,"Fixture track","Offline artist",""),
                    new SearchItem("spotify:track:other","Other track","Another artist","")));
            });
            context.getInput().pressKey(SpotifyKeys.Action.OPEN.mapping);
            context.waitForScreen(null);
            context.getInput().pressKey(SpotifyKeys.Action.OPEN.mapping);
            context.waitForScreen(SpotifyScreen.class);
            context.takeScreenshot("spotify-active-track");
            context.runOnClient(client->{
                try {
                    var open=SpotifyScreen.class.getDeclaredMethod("openPlaylist",SearchItem.class);
                    open.setAccessible(true);
                    open.invoke(client.screen,new SearchItem("spotify:playlist:fixture","Fixture playlist","Offline curator",""));
                }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
            });
            context.waitTicks(3);
            context.takeScreenshot("spotify-playlist-controls");
            for(String field:new String[]{"playlistPlay","playlistShuffle"}) {
                context.waitFor(client->{
                    Button b=(Button)screenField(client.screen,field,null);
                    return b!=null&&b.active;
                },100);
                double[] pos=context.computeOnClient(client->{
                    Button b=(Button)screenField(client.screen,field,null);
                    check(b!=null&&b.active,"Playlist control unavailable: "+field);
                    return new double[]{b.getX()+b.getWidth()/2.0,b.getY()+b.getHeight()/2.0};
                });
                var requestCounter=(java.util.concurrent.atomic.AtomicLong)field("playlistRequest");
                long beforeRequest=requestCounter.get();
                cursor(context,pos[0],pos[1]);
                context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
                context.waitFor(client->!(Boolean)screenField(client.screen,"playlistStarting",null),100);
                check(requestCounter.get()==beforeRequest+1,"Playlist button did not dispatch playback: "+field);
                context.runOnClient(client->{
                    check(((Button)screenField(client.screen,"playlistPlay",null)).active
                          &&((Button)screenField(client.screen,"playlistShuffle",null)).active,
                          "Playlist controls not re-enabled after failure");
                });
            }
            clickButton(context,"Voltar");
            context.runOnClient(client->check(screenField(client.screen,"mode",null).toString().equals("SEARCH"),"Voltar did not restore playlist origin"));
            var prior=context.computeOnClient(client->screenField(client.screen,"results",null));
            clickButton(context,"Playlist");
            context.runOnClient(client->check(screenField(client.screen,"mode",null).toString().equals("LIBRARY"),"Playlist tab did not open library"));
            clickButton(context,"Voltar");
            context.runOnClient(client->{
                check(screenField(client.screen,"mode",null).toString().equals("SEARCH"),"Voltar did not restore search");
                check(screenField(client.screen,"results",null).equals(prior),"Search results lost when returning from library");
                check(((List<?>)screenField(client.screen,"libraryItems",null)).isEmpty(),"Library data was retained in hidden screen");
            });
            clickButton(context,"X");
            context.waitForScreen(null);


            context.getInput().pressKey(SpotifyKeys.Action.MINI.mapping);
            check(!store.get().hudEnabled(), "HUD key did not turn off HUD");
            context.getInput().pressKey(SpotifyKeys.Action.MINI.mapping);
            check(store.get().hudEnabled(), "HUD key did not restore HUD");

            context.getInput().pressKey(GLFW.GLFW_KEY_T);
            context.waitForScreen(net.minecraft.client.gui.screens.ChatScreen.class);
            context.runOnClient(client->{
                check(MiniPlayers.needsCover(client,SpotifyModClient.spotify(),store.get()),"Chat hid HUD");
                store.update(p->p.withScreenPlayer(false));
                check(MiniPlayers.needsCover(client,SpotifyModClient.spotify(),store.get()),"Chat HUD incorrectly depends on menu overlay");
                store.update(p->p.withScreenPlayer(true));
            });
            context.getInput().pressKey(GLFW.GLFW_KEY_M);
            check(store.get().hudEnabled(),"Chat text triggered a HUD shortcut");
            context.takeScreenshot("spotify-hud-chat");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);
            // The earlier negative-path playlist checks intentionally cause offline failure toasts.
            // Clear these fixture notifications before the visual checks so they cannot cover the HUD.
            context.runOnClient(client->client.getToastManager().clear());
            // Real render lifecycle through all twelve format/size combinations.
            for (var format : PlayerPreferences.Format.values()) for (var size : PlayerPreferences.Size.values()) {
                context.runOnClient(client -> store.update(p -> p.withAppearance(format, size)));
                context.waitTicks(2);
                if (size == PlayerPreferences.Size.MEDIUM)
                    context.takeScreenshot("spotify-hud-" + format.name().toLowerCase(java.util.Locale.ROOT));
            }
            context.runOnClient(client->store.update(p->p.withAppearance(PlayerPreferences.Format.CARD,PlayerPreferences.Size.LARGE)));
            context.waitTicks(2);
            context.takeScreenshot("spotify-hud-card-large");
            context.getInput().pressKey(GLFW.GLFW_KEY_F1);
            context.runOnClient(client -> check(client.options.hideGui, "F1 did not hide the Minecraft HUD"));
            context.takeScreenshot("spotify-hud-hidden-f1");
            context.getInput().pressKey(GLFW.GLFW_KEY_F1);
            context.runOnClient(client -> check(!client.options.hideGui, "F1 did not restore the Minecraft HUD"));
            context.runOnClient(client -> store.update(p -> p.withAppearance(PlayerPreferences.Format.SIMPLE, PlayerPreferences.Size.MEDIUM)));
            context.getInput().pressKey(SpotifyKeys.Action.EDIT.mapping);
            context.waitForScreen(HudEditorScreen.class);
            var simplePlace=context.computeOnClient(client->PanelLayout.place(store.get().profile(),store.get().hudPosition(),client.screen.width,client.screen.height));
            var simplePencil=simplePlace.template().edit();
            cursor(context,simplePlace.x()+(simplePencil.x()+simplePencil.w()/2.0)*simplePlace.scale(),simplePlace.y()+(simplePencil.y()+simplePencil.h()/2.0)*simplePlace.scale());
            context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            context.waitForScreen(HudStudioScreen.class);
            // The hidden controls are available to any preset; show one through its actual checkbox.
            clickButton(context,"[ ]");
            check(PanelLayout.template(store.get().profile()).visible(HudProfile.Element.ARTIST),"Simple preset could not add artist");
            clickButton(context,"Título");
            context.runOnClient(client->{
                var inputs=client.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
                inputs.get(0).setValue("#FFC864");
            });
            check(store.get().profile().colors().override(HudProfile.Element.TITLE,false)==0xFFFFC864,"Simple preset color did not persist");
            context.takeScreenshot("spotify-simple-custom-editor");
            clickButton(context,"Concluir");
            context.waitForScreen(HudEditorScreen.class);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);
            context.runOnClient(client -> store.update(p -> p.withAppearance(PlayerPreferences.Format.WIDE, PlayerPreferences.Size.MEDIUM)));

            context.getInput().pressKey(SpotifyKeys.Action.EDIT.mapping);
            context.waitForScreen(HudEditorScreen.class);
            dragPanel(context, true, .12, .72);
            context.getInput().pressKey(GLFW.GLFW_KEY_R);
            check(store.get().hudPosition().equals(PlayerPreferences.DEFAULT.hudPosition()), "Reset hotkey did not restore HUD origin");
            dragPanel(context, true, .12, .72);
            context.takeScreenshot("spotify-hud-position");
            testStudio(context);
            context.waitForScreen(HudEditorScreen.class);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);

            testCustomFormats(context);

            // ESC menu renders the SAME overlay; a real click proves it exists and captures input.
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(net.minecraft.client.gui.screens.PauseScreen.class);
            clickLyrics(context,false);
            check(!store.get().lyricsEnabled(),"Pause menu overlay did not respond");
            clickLyrics(context,false);
            check(store.get().lyricsEnabled(),"Pause menu overlay did not restore lyrics");
            context.getInput().pressKey(SpotifyKeys.Action.LYRICS.mapping);
            check(!store.get().lyricsEnabled(),"Native key in pause menu failed");
            context.getInput().pressKey(SpotifyKeys.Action.LYRICS.mapping);
            check(store.get().lyricsEnabled(),"Native key in pause menu did not restore lyrics");
            context.takeScreenshot("spotify-pause-overlay");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);
            testRoomNetwork(context);
            testRelayNetwork(context);
            testStoredTransportRecovery(context);
            // Inventory is a real world-interaction screen, not a custom stand-in.
            context.getInput().pressKey(options -> options.keyInventory);
            context.waitFor(client -> client.screen instanceof AbstractContainerScreen<?>, 120);
            dragPanel(context, false, .72, .68);
            clickLyrics(context, false);
            check(!store.get().lyricsEnabled(), "Inventory lyric button did not toggle");
            clickLyrics(context, false);
            check(store.get().lyricsEnabled(), "Inventory lyric button did not restore lyrics");
            context.takeScreenshot("spotify-inventory-miniplayer");
            context.getInput().resizeWindow(854, 480);
            context.waitTicks(5);
            dragPanel(context, false, .2, .2);
            context.takeScreenshot("spotify-inventory-resized");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);
            // A real hotbar selection packet must reach the server before opening the next menu.
            // Otherwise a delayed InventoryScreen close packet can close the newly opened chest
            // on heavily loaded software-rendered runners, leaving only a client-side ghost menu.
            acknowledgeHotbarInput(context,world);
            // An actual server-backed chest menu validates that overlay input never drops or moves
            // a carried stack, while clicks outside remain vanilla.
            context.runOnClient(client -> store.update(p -> p.withAppearance(PlayerPreferences.Format.COMPACT, PlayerPreferences.Size.SMALL)
                    .withPosition(false, new PlayerPreferences.Position(1, 0))));
            world.getServer().runOnServer(server -> {
                var chest = new SimpleContainer(27);
                chest.setItem(0, new ItemStack(Items.STONE, 3));
                server.getPlayerList().getPlayers().getFirst().openMenu(new SimpleMenuProvider(
                        (id, inventory, player) -> ChestMenu.threeRows(id, inventory, chest),
                        Component.literal("Fixture chest")));
            });
            context.waitForScreen(ContainerScreen.class);
            testChestClicks(context, world);
            context.takeScreenshot("spotify-chest-miniplayer");
            context.runOnClient(client->{
                var cache=(PlaylistCache)field("playlistCache");
                cache.put("library",LookupResult.success(java.util.List.of(new SearchItem("spotify:playlist:fixture","Fixture","",""))),System.nanoTime(),cache.epoch());
                check(cache.get("library",System.nanoTime())!=null,"Cache setup failed");
            });
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            context.waitForScreen(null);
        } finally {
            context.waitFor(client->SpotifyModClient.spotify().state().uri().isEmpty(),200);
            context.runOnClient(client -> {
                check(((PlaylistCache)field("playlistCache")).get("library",System.nanoTime())==null,"World disconnect retained playlist metadata");
                check(((TrackCache<?>)field("lyricCache")).get(URI,System.nanoTime())==null,"World disconnect retained lyrics");
                clearFixture();
                store.update(p -> original);
                SpotifyKeys.rebind(client, SpotifyKeys.Action.OPEN, SpotifyKeys.Action.OPEN.mapping.getDefaultKey());
            });
        }
    }

    /** Drive the actual service's worker/tick with a fake network and monotonic clock.
     * Never connects to Spotify or uses the real credentials file. */
    private static void testStoredTransportRecovery(ClientGameTestContext context){
        java.nio.file.Path dir=null;
        SpotifyService fixture=null;
        java.util.concurrent.ExecutorService executor=null;
        try{
            dir=java.nio.file.Files.createTempDirectory("spotify-recovery-fixture");
            var credentials=dir.resolve("credentials.json");
            java.nio.file.Files.writeString(credentials,"synthetic fixture");
            long sec=1_000_000_000L;
            var clock=new java.util.concurrent.atomic.AtomicLong();
            var calls=new java.util.concurrent.atomic.AtomicInteger();
            var permanent=new java.util.concurrent.atomic.AtomicBoolean();
            var linkage=new java.util.concurrent.atomic.AtomicBoolean();
            var completed=new java.util.concurrent.atomic.AtomicBoolean();
            fixture=new SpotifyService(dir.toFile(),()->PlayerPreferences.DEFAULT,file->{
                check(file.equals(credentials.toFile()),"Recovery used unrelated credentials");
                calls.incrementAndGet();
                if(linkage.get())throw new NoClassDefFoundError("Synthetic missing dependency");
                if(permanent.get())throw new IllegalStateException("Synthetic auth rejection");
                throw new java.net.SocketException("Synthetic connection reset");
            },clock::get);
            var service=fixture;
            var workerField=SpotifyService.class.getDeclaredField("worker");workerField.setAccessible(true);
            executor=(java.util.concurrent.ExecutorService)workerField.get(service);
            context.runOnClient(client->service.loginStored(error->{
                check(error==null,"Transient initial failure reported as terminal");completed.set(true);
            }));
            context.waitFor(client->completed.get(),120);
            check(calls.get()==1&&!service.isConnected()&&service.transportDown(),"Initial failure not registered");
            for(long due:new long[]{10,40,100}){
                int before=calls.get();
                clock.set(due*sec-1);
                context.runOnClient(client->service.tick());
                executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
                check(calls.get()==before,"Retry started before backoff");
                clock.set(due*sec);
                context.runOnClient(client->{for(int i=0;i<100;i++)service.tick();});
                executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
                check(calls.get()==before+1&&!service.isConnected(),"Null-session retry lost or duplicated");
            }
            check(service.connectionStatus().contains("use Reconectar"),"Budget exhaustion not surfaced");
            clock.set(1000*sec);context.runOnClient(client->service.tick());
            executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            check(calls.get()==4,"Retry budget exceeded");

            // New world: a fresh budget, but leaving before its deadline cancels all queued work.
            context.runOnClient(client->{service.close();service.loginStored(error->{});});
            executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            check(calls.get()==5,"New world did not start a new attempt");
            context.runOnClient(client->service.close());
            executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            clock.set(2000*sec);context.runOnClient(client->service.tick());
            executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            check(calls.get()==5,"Old-world retry leaked");

            permanent.set(true);
            var rejected=new java.util.concurrent.atomic.AtomicBoolean();
            context.runOnClient(client->service.loginStored(error->rejected.set(error instanceof IllegalStateException)));
            context.waitFor(client->rejected.get(),120);
            clock.set(3000*sec);context.runOnClient(client->service.tick());
            executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            check(calls.get()==6,"Permanent rejection was retried");
            // A JVM linkage failure used to escape the worker without completion or diagnostics.
            linkage.set(true);
            var failedLinkage=new java.util.concurrent.atomic.AtomicBoolean();
            context.runOnClient(client->service.loginStored(error->failedLinkage.set(error!=null&&error.getCause() instanceof NoClassDefFoundError)));
            context.waitFor(client->failedLinkage.get(),120);
            check(service.connectionStatus().contains("use Reconectar")&&!service.isConnected(),"Linkage failure not surfaced");
            check(com.saymuc.spotifymod.report.ReportDiagnostics.snapshot().stream().anyMatch(
                event->event.event().equals("LOGIN")&&event.exception().equals("java.lang.NoClassDefFoundError")),"Missing structured linkage diagnosis");
            clock.set(4000*sec);context.runOnClient(client->service.tick());
            executor.submit(()->{}).get(5,java.util.concurrent.TimeUnit.SECONDS);
            check(calls.get()==7,"Linkage failure was retried");
            check(java.nio.file.Files.readString(credentials).equals("synthetic fixture"),"Credentials changed");
        }catch(Exception ex){throw new AssertionError("Stored transport recovery fixture",ex);}
        finally{
            if(fixture!=null)fixture.close();
            if(executor!=null){
                executor.shutdown();
                try{check(executor.awaitTermination(5,java.util.concurrent.TimeUnit.SECONDS),"Fixture worker leaked");}
                catch(InterruptedException ex){Thread.currentThread().interrupt();throw new AssertionError(ex);}
            }
            if(dir!=null)try{java.nio.file.Files.deleteIfExists(dir.resolve("credentials.json"));java.nio.file.Files.deleteIfExists(dir);}
            catch(java.io.IOException ex){throw new AssertionError(ex);}
        }
    }

    /** Real Fabric client/server payload round trips in the integrated Minecraft world.
     * Spotify audio is intentionally not used; the track data is synthetic. */
    private static void testRoomNetwork(ClientGameTestContext context){
        context.runOnClient(client->{try{PartyClient.get().configureRelayFixture("","");}
            catch(java.io.IOException e){throw new AssertionError(e);}});
        // This test deliberately creates an offline host without real Spotify capability.
        // Prevent automatic external metadata discovery for its fabricated track IDs.
        var previous=context.computeOnClient(client->{
            try{var field=PartyClient.class.getDeclaredField("guestResolver");field.setAccessible(true);
                var old=(RoomAudioResolver)field.get(PartyClient.get());
                field.set(PartyClient.get(),new RoomAudioResolver(java.util.List.of()));return old;
            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        });
        try{
        context.waitFor(client->PartyClient.get().available(),120);
        context.runOnClient(client->PartyClient.get().refresh());
        context.waitFor(client->PartyClient.get().snapshot()!=null,120);
        context.runOnClient(client->check(Arrays.stream(client.options.keyMappings).anyMatch(k->k==SpotifyKeys.Action.ROOMS.mapping),"Missing native rooms mapping"));
        context.getInput().pressKey(SpotifyKeys.Action.ROOMS.mapping);
        context.waitForScreen(MusicRoomsScreen.class);
        context.takeScreenshot("spotify-room-browser");
        context.getInput().pressKey(SpotifyKeys.Action.ROOMS.mapping);
        context.waitForScreen(null);
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitForScreen(net.minecraft.client.gui.screens.PauseScreen.class);
        clickButton(context,"♫ Salas de música");
        context.waitForScreen(MusicRoomsScreen.class);
        // Fixture only: exercise capability over the actual Minecraft transport, without impersonating a Spotify login.
        context.runOnClient(client->PartyClient.get().send(com.saymuc.spotifymod.party.RoomProtocol.Command.of(
            com.saymuc.spotifymod.party.RoomProtocol.Action.CAPABILITY).flag(true)));
        context.waitTicks(5);
        context.runOnClient(client->PartyClient.get().send(com.saymuc.spotifymod.party.RoomProtocol.Command.of(
            com.saymuc.spotifymod.party.RoomProtocol.Action.CREATE).settings("Fixture room",8,
            com.saymuc.spotifymod.party.RoomProtocol.Permission.ALLOW,"")));
        context.waitFor(client->PartyClient.get().active(),120);
        context.takeScreenshot("spotify-room-created");
        clickButton(context,"Abrir player");
        context.waitForScreen(SpotifyScreen.class);
        context.runOnClient(client->{
            state().set(PlaybackState.EMPTY.withTrack(URI,"Fixture track","Artist","",180000,""));
            screenField(client.screen,"results",List.of(new SearchItem("spotify:track:0000000000000000000001","Synthetic track","Fixture","",180000)));
            try{
                var rebuild=net.minecraft.client.gui.screens.Screen.class.getDeclaredMethod("rebuildWidgets");
                rebuild.setAccessible(true);rebuild.invoke(client.screen);
            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        });
        context.waitTicks(3);
        var row=context.computeOnClient(client->new double[]{((int)screenField(client.screen,"left",null)+(int)screenField(client.screen,"right",null))/2.0,(int)screenField(client.screen,"listTop",null)+16});
        cursor(context,row[0],row[1]);context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitFor(client->PartyClient.get().active()&&PartyClient.get().room().current()!=null,120);
        context.runOnClient(client->check(PartyClient.get().room().playing(),"Room did not start fixture"));
        context.takeScreenshot("spotify-party-player");
        clickButton(context,"Salas de música");
        context.waitForScreen(MusicRoomsScreen.class);
        context.takeScreenshot("spotify-room-playing");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitForScreen(SpotifyScreen.class);
        clickButton(context,"X");
        context.waitForScreen(null);
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitForScreen(net.minecraft.client.gui.screens.PauseScreen.class);
        context.runOnClient(client->check(PartyClient.get().active(),"Closing room window left membership"));
        clickButton(context,"♫ Salas de música");
        context.waitForScreen(MusicRoomsScreen.class);
        context.runOnClient(client->PartyClient.get().send(com.saymuc.spotifymod.party.RoomProtocol.Command.of(
            com.saymuc.spotifymod.party.RoomProtocol.Action.LEAVE)));
        context.waitFor(client->!PartyClient.get().active(),120);
        context.runOnClient(client->PartyClient.get().send(com.saymuc.spotifymod.party.RoomProtocol.Command.of(
            com.saymuc.spotifymod.party.RoomProtocol.Action.CAPABILITY).flag(false)));
        context.runOnClient(client->state().set(PlaybackState.EMPTY.withTrack(URI,"Fixture track","Offline artist","Test album",180000,"fixture").withPosition(42000).withPlaying(true).withVolume(35)));
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitForScreen(net.minecraft.client.gui.screens.PauseScreen.class);
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitForScreen(null);
        }finally{context.runOnClient(client->{
            try{var field=PartyClient.class.getDeclaredField("guestResolver");field.setAccessible(true);field.set(PartyClient.get(),previous);}
            catch(ReflectiveOperationException e){throw new AssertionError(e);}
        });}
    }

    /** Real HTTP room transport from a running Minecraft client, independent of Fabric packets.
     * Host, authorized MP3 source, decoded PCM output, covers and lyrics use synthetic local fixtures. */
    private static void testRelayNetwork(ClientGameTestContext context){
        final String key="fixture-relay-key-1234", token="a".repeat(64);
        final String uri="spotify:track:0000000000000000000009",nextUri="spotify:track:0000000000000000000010";
        final String art="https://i.scdn.co/image/"+"b".repeat(40);
        java.nio.file.Path dir=null;
        com.sun.net.httpserver.HttpServer media=null;
        RoomAudioPlayback originalAudio=null;
        RoomAudioResolver originalEndpoint=null;
        SpotifyService.LyricsFetcher originalLyricFetcher=null;
        java.util.function.Function<String,byte[]> originalCoverFetcher=null;
        try{
            dir=java.nio.file.Files.createTempDirectory("relay-client-fixture");
            try(var relay=new com.saymuc.spotifymod.party.RoomRelay(new java.net.InetSocketAddress("127.0.0.1",0),key,dir.resolve("bans.txt"))){
                relay.start();
                String endpoint="http://127.0.0.1:"+relay.port();
                // The external host must advertise the same Minecraft world as the test client.
                String scope=context.computeOnClient(client->ClientPlatform.get().roomScope());
                check(!scope.isBlank(),"Client world scope missing");
                var track=new com.saymuc.spotifymod.party.RoomProtocol.Track(uri,"Relay fixture","Offline artist",art,180000);
                var nextTrack=new com.saymuc.spotifymod.party.RoomProtocol.Track(nextUri,"Next fixture","Next artist","",180000);
                var command=com.saymuc.spotifymod.party.RoomProtocol.Command.of(com.saymuc.spotifymod.party.RoomProtocol.Action.CREATE)
                    .settings("External fixture",8,com.saymuc.spotifymod.party.RoomProtocol.Permission.ALLOW,"").track(track).value(42000).flag(true);
                var gson=new com.google.gson.Gson();
                var req=java.net.http.HttpRequest.newBuilder(java.net.URI.create(endpoint+"/v1/room"))
                    .header("Authorization","Bearer "+token).header("X-Room-Key",key)
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(gson.toJson(new com.saymuc.spotifymod.party.RelayWire.Request("External host",command,true,scope)))).build();
                var reply=java.net.http.HttpClient.newHttpClient().send(req,java.net.http.HttpResponse.BodyHandlers.ofString());
                check(reply.statusCode()==200,"Relay fixture host failed");
                var room=gson.fromJson(reply.body(),com.saymuc.spotifymod.party.RelayWire.Response.class).snapshot().room();
                check(room!=null&&room.current()!=null&&room.positionMs()>=42000,"Seeded room missing current track");
                var enqueue=com.saymuc.spotifymod.party.RoomProtocol.Command.of(com.saymuc.spotifymod.party.RoomProtocol.Action.ADD).track(nextTrack);
                var enqueueRequest=java.net.http.HttpRequest.newBuilder(java.net.URI.create(endpoint+"/v1/room"))
                    .header("Authorization","Bearer "+token).header("X-Room-Key",key)
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(gson.toJson(new com.saymuc.spotifymod.party.RelayWire.Request("External host",enqueue,true,scope)))).build();
                var enqueueResponse=java.net.http.HttpClient.newHttpClient().send(enqueueRequest,java.net.http.HttpResponse.BodyHandlers.ofString());
                check(enqueueResponse.statusCode()==200&&gson.fromJson(enqueueResponse.body(),com.saymuc.spotifymod.party.RelayWire.Response.class).snapshot().room().queue().size()==1,"Next-track fixture not queued");
                byte[] sample;
                try(var input=MiniPlayerClientGameTest.class.getResourceAsStream("/room-audio-sine.mp3")){
                    check(input!=null,"Synthetic MP3 fixture missing");sample=input.readAllBytes();
                }
                media=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
                media.createContext("/stream",x->{
                    var headers=x.getResponseHeaders();
                    headers.set("Content-Type","audio/mpeg");headers.set("X-Room-Track-Uri",uri);
                    headers.set("X-Room-Duration-Ms","180000");
                    String query=x.getRequestURI().getRawQuery();
                    String requested=query.substring(query.lastIndexOf("startMs=")+8);
                    headers.set("X-Room-Start-Ms",requested);
                    x.sendResponseHeaders(200,sample.length);
                    try(var out=x.getResponseBody()){out.write(sample);}finally{x.close();}
                });media.start();
                var authorized=new RoomAudioEndpoint(java.net.URI.create("http://127.0.0.1:"+media.getAddress().getPort()+"/stream"));
                var heard=new java.util.concurrent.atomic.AtomicInteger();
                var released=new java.util.concurrent.atomic.AtomicInteger();
                var fixtureEngine=new RoomAudioEngine(authorized,RoomLavaMp3::decode,RoomFfmpeg::decode);
                var fixturePlayback=new RoomAudioPlayback(fixtureEngine::open,f->new RoomAudioPlayback.Output(){
                    public void write(RoomAudioPlayback.Frame frame,int volume)throws Exception{
                        for(int i=0;i<frame.count();i++)if(Math.abs((int)frame.samples()[i])>500){heard.incrementAndGet();break;}
                        Thread.sleep(Math.max(1,(long)frame.duration()));
                    }
                    public long queuedMs(){return 0;}public void pause(boolean b){}public void flush(){}
                    public void close(){released.incrementAndGet();}
                });
                var audioField=PartyClient.class.getDeclaredField("guestAudio");audioField.setAccessible(true);
                var endpointField=PartyClient.class.getDeclaredField("guestResolver");endpointField.setAccessible(true);
                originalAudio=(RoomAudioPlayback)audioField.get(PartyClient.get());originalEndpoint=(RoomAudioResolver)endpointField.get(PartyClient.get());
                var lyricField=SpotifyService.class.getDeclaredField("lyricFetcher");lyricField.setAccessible(true);
                var coverField=SpotifyService.class.getDeclaredField("coverFetcher");coverField.setAccessible(true);
                originalLyricFetcher=(SpotifyService.LyricsFetcher)lyricField.get(SpotifyModClient.spotify());
                @SuppressWarnings("unchecked") var originalCover=(java.util.function.Function<String,byte[]>)coverField.get(SpotifyModClient.spotify());
                originalCoverFetcher=originalCover;
                var lookupCurrent=new java.util.concurrent.atomic.AtomicBoolean();
                var lookupNext=new java.util.concurrent.atomic.AtomicBoolean();
                var fetchedCover=new java.util.concurrent.atomic.AtomicBoolean();
                var image=new BufferedImage(32,32,BufferedImage.TYPE_INT_RGB);
                for(int yy=0;yy<32;yy++)for(int xx=0;xx<32;xx++)image.setRGB(xx,yy,0x205060|(xx*3<<8));
                var buffer=new ByteArrayOutputStream();ImageIO.write(image,"png",buffer);byte[] png=buffer.toByteArray();
                SpotifyService.LyricsFetcher fixtureLyrics=(id,artist,title,duration)->{
                    if(id.equals(uri))lookupCurrent.set(artist.equals("Offline artist")&&title.equals("Relay fixture")&&duration==180000);
                    if(id.equals(nextUri))lookupNext.set(artist.equals("Next artist")&&title.equals("Next fixture")&&duration==180000);
                    return new Lyrics(id,false,List.of(new Lyrics.Line(0,"First synthetic line"),new Lyrics.Line(40000,"Room timeline synthetic line"),new Lyrics.Line(80000,"Next synthetic line")));
                };
                java.util.function.Function<String,byte[]> fixtureCover=url->{if(art.equals(url)){fetchedCover.set(true);return png;}return null;};
                context.runOnClient(client->{
                    try{
                        lyricField.set(SpotifyModClient.spotify(),fixtureLyrics);
                        coverField.set(SpotifyModClient.spotify(),fixtureCover);
                        SpotifyModClient.preferences().update(p->p.withLyrics(true));
                        audioField.set(PartyClient.get(),fixturePlayback);endpointField.set(PartyClient.get(),new RoomAudioResolver(java.util.List.of(authorized)));
                        PartyClient.get().configureRelayFixture(endpoint,key);PartyClient.get().open(null);
                    }
                    catch(java.io.IOException|ReflectiveOperationException e){throw new AssertionError(e);}
                });
                context.waitForScreen(MusicRoomsScreen.class);
                context.waitFor(client->PartyClient.get().snapshot()!=null&&PartyClient.get().viaRelay()&&PartyClient.get().snapshot().rooms().stream().anyMatch(r->r.id().equals(room.id())&&r.sameServer()),200);
                // Exercise the actual directory widgets, including both filters.
                context.waitFor(client->client.screen instanceof MusicRoomsScreen rooms&&sharedButton(rooms.root(),"Entrar")!=null,120);
                clickButton(context,"Amigos");
                context.runOnClient(client->check(sharedButton(((MusicRoomsScreen)client.screen).root(),"Entrar")==null,"Non-friend appeared in friends directory"));
                clickButton(context,"Servidor");
                clickButton(context,"Entrar");
                context.waitFor(client->PartyClient.get().active(),200);
                context.runOnClient(client->{
                    check(PartyClient.get().room().current().track().uri().equals(uri),"Relay track missing");
                    check(SpotifyModClient.spotify().viewState().positionMs()>=42000,"Relay timeline not carried");
                    check(!PartyClient.get().host(),"External identity was confused with Minecraft identity");
                });
                context.waitFor(client->heard.get()>5,200);
                context.runOnClient(client->{
                    check(PartyClient.get().localGuest(),"Guest routing incorrect");
                    check(PartyClient.get().room().current().track().uri().equals(uri),"Guest audio replaced Spotify metadata");
                    check(sharedButton(((MusicRoomsScreen)client.screen).root(),"Abrir vídeo")==null,"Unexpected browser player");
                });
                context.takeScreenshot("spotify-external-relay-room");
                clickButton(context,"Abrir player");context.waitForScreen(SpotifyScreen.class);
                context.waitFor(client->{
                    var player=SpotifyModClient.spotify();
                    return lookupCurrent.get()&&lookupNext.get()&&fetchedCover.get()&&CoverTextures.get(uri)!=null
                        &&player.lyrics().uri().equals(uri)&&!player.lyrics().lines().isEmpty()
                        &&((TrackCache<?>)field("lyricCache")).get(nextUri,System.nanoTime())!=null;
                },200);
                context.runOnClient(client->{
                    var player=SpotifyModClient.spotify();var view=player.viewState();var lyrics=player.lyrics();
                    check(!player.hasPremium()&&!player.state().uri().equals(uri),"Fixture must not use a Spotify session");
                    check(view.title().equals("Relay fixture")&&view.artist().equals("Offline artist")&&view.coverId().equals(art),"Guest metadata lost");
                    check(view.durationMs()==180000&&Math.abs(player.viewPositionMs()-PartyClient.get().position())<100,"Incorrect lyrics clock");
                    check(lyrics.indexAt(player.viewPositionMs())==1,"Guest lyrics do not follow room timeline");
                });
                context.takeScreenshot("spotify-guest-cover-lyrics");
                context.runOnClient(client->PartyClient.get().send(com.saymuc.spotifymod.party.RoomProtocol.Command.of(com.saymuc.spotifymod.party.RoomProtocol.Action.LEAVE)));
                context.waitFor(client->!PartyClient.get().active(),200);
                context.waitFor(client->fixturePlayback.state()==RoomAudioPlayback.State.IDLE&&released.get()>0,200);
                int afterLeave=heard.get();context.waitTicks(10);
                check(heard.get()==afterLeave,"Audio continued outside room");
                context.runOnClient(client->check(!SpotifyModClient.spotify().lyrics().uri().equals(uri),"Guest lyrics remained outside room"));
                context.runOnClient(client->{
                    try{PartyClient.get().configureRelayFixture("","");client.setScreen(null);}
                    catch(java.io.IOException e){throw new AssertionError(e);}
                });
            }
        }catch(Exception e){throw new AssertionError(e);}
        finally{
            var restoreAudio=originalAudio;var restoreEndpoint=originalEndpoint;
            var restoreLyrics=originalLyricFetcher;var restoreCover=originalCoverFetcher;
            if(restoreAudio!=null&&restoreEndpoint!=null)context.runOnClient(client->{
                try{
                    var a=PartyClient.class.getDeclaredField("guestAudio");a.setAccessible(true);
                    var e=PartyClient.class.getDeclaredField("guestResolver");e.setAccessible(true);
                    ((RoomAudioPlayback)a.get(PartyClient.get())).shutdown();a.set(PartyClient.get(),restoreAudio);e.set(PartyClient.get(),restoreEndpoint);
                    if(restoreLyrics!=null){var l=SpotifyService.class.getDeclaredField("lyricFetcher");l.setAccessible(true);l.set(SpotifyModClient.spotify(),restoreLyrics);}
                    if(restoreCover!=null){var c=SpotifyService.class.getDeclaredField("coverFetcher");c.setAccessible(true);c.set(SpotifyModClient.spotify(),restoreCover);}
                }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
            });
            if(media!=null)media.stop(0);
            if(dir!=null)try{java.nio.file.Files.deleteIfExists(dir.resolve("bans.txt"));java.nio.file.Files.deleteIfExists(dir);}catch(java.io.IOException ignored){}
        }
    }

    private static void testCustomFormats(ClientGameTestContext context) {
        var store=SpotifyModClient.preferences();var original=store.get();
        context.runOnClient(client->client.setScreen(new HudFormatsScreen(null)));
        context.waitForScreen(HudFormatsScreen.class);
        clickButton(context,"Novo formato");
        context.waitForScreen(HudStudioScreen.class);
        check(store.get().profile().format()==PlayerPreferences.Format.CUSTOM,"New format not selected");
        for(var e:HudProfile.Element.values())check(!PanelLayout.template(store.get().profile()).visible(e),"New canvas not empty");
        context.runOnClient(client->{
            var fields=client.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
            fields.get(2).setValue("Fixture canvas");
        });
        clickButton(context,"[ ]");clickButton(context,"[ ]");
        check(PanelLayout.template(store.get().profile()).visible(HudProfile.Element.COVER),"Custom cover not enabled");
        check(PanelLayout.template(store.get().profile()).visible(HudProfile.Element.TITLE),"Custom title not enabled");
        clickButton(context,"RGB");
        context.waitForScreen(HudStudioScreen.class);
        var square=context.computeOnClient(client->((HudStudioScreen)client.screen).popupSquare());
        check(square!=null,"RGB did not open inline");
        cursor(context,square[0],square[1]);context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);context.waitTicks(5);
        check(store.get().profile().colors().override(HudProfile.Element.TITLE,false)!=null,"Saturation square ignored pointer");
        context.takeScreenshot("spotify-hud-color-picker");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.runOnClient(client->client.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue("#52AB91"));
        check(store.get().profile().colors().override(HudProfile.Element.TITLE,false)==0xFF52AB91,"Palette HEX did not save");
        clickButton(context,"Sem fundo");
        check(store.get().profile().colors().override(HudProfile.Element.TITLE,true)==0,"Transparency was not persisted");
        var panel=context.computeOnClient(client->((HudStudioScreen)client.screen).preview());
        double x=panel.x()+(panel.template().width()-3)*panel.scale(),y=panel.y()+(panel.template().height()-3)*panel.scale();
        cursor(context,x,y);context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);context.waitTick();
        cursor(context,x-15,y-8);context.waitTicks(2);context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);context.waitTick();
        check(store.get().profile().canvas().width()<HudProfile.Canvas.DEFAULT.width(),"Custom parent did not resize");
        check(PanelLayout.template(store.get().profile()).visible(HudProfile.Element.TITLE),"Resize lost title");
        context.takeScreenshot("spotify-custom-format");
        clickButton(context,"Concluir");context.waitForScreen(HudFormatsScreen.class);
        clickButton(context,"Copiar JSON");
        var parsed=HudProfileJson.importProfile(context.computeOnClient(client->client.keyboardHandler.getClipboard()));
        check(parsed.name().equals("Fixture canvas")&&parsed.canvas().equals(store.get().profile().canvas()),"Custom format export missing data");
        clickButton(context,"Colar JSON");
        check(store.get().hudProfiles().profiles().size()==original.hudProfiles().profiles().size()+2,"Custom import not created");
        clickButton(context,"Voltar");context.waitForScreen(null);
        context.runOnClient(client->store.update(p->original));
    }

    private static void testStudio(ClientGameTestContext context) {
        var store=SpotifyModClient.preferences();
        var original=store.get();
        var panel=context.computeOnClient(client->PanelLayout.place(original.profile(),original.hudPosition(),client.screen.width,client.screen.height));
        // Resize via real corner drag.
        double x=panel.x()+panel.template().width()*panel.scale()-1.5,y=panel.y()+panel.template().height()*panel.scale()-1.5;
        cursor(context,x,y);
        context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTick();
        cursor(context,x+42,y+30);
        context.waitTicks(2);context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);context.waitTick();
        check(store.get().profile().scale()>original.profile().scale(),"Outer edge resize did not persist");
        var sized=store.get();
        var after=context.computeOnClient(client->PanelLayout.place(sized.profile(),sized.hudPosition(),client.screen.width,client.screen.height));
        var pencil=after.template().edit();
        cursor(context,after.x()+(pencil.x()+pencil.w()/2.0)*after.scale(),after.y()+(pencil.y()+pencil.h()/2.0)*after.scale());
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitForScreen(HudStudioScreen.class);
        clickButton(context,"Anterior");
        clickButton(context,"Rótulo da tecla: Sim");
        check(!store.get().showShortcutLabel(HudProfile.Element.PREVIOUS),"Individual shortcut label was not hidden");
        check(store.get().showShortcutLabel(HudProfile.Element.PLAY),"Individual toggle changed another control");
        context.takeScreenshot("spotify-individual-shortcut-label");
        clickButton(context,"Painel");
        clickButton(context,"Rótulos globais: Sim");
        check(!store.get().showShortcutLabel(HudProfile.Element.PLAY),"Global editor toggle failed");
        clickButton(context,"Rótulos globais: Não");
        check(!store.get().showShortcutLabel(HudProfile.Element.PREVIOUS),"Global restore lost individual setting");
        clickButton(context,"Anterior");clickButton(context,"Rótulo da tecla: Não");
        var base=PanelLayout.template(store.get().profile()).box(HudProfile.Element.COVER);
        clickButton(context,"[x]");
        check(!PanelLayout.template(store.get().profile()).visible(HudProfile.Element.COVER),"Checkbox did not hide cover");
        clickButton(context,"[ ]");
        check(PanelLayout.template(store.get().profile()).box(HudProfile.Element.COVER).equals(base),"Cover did not return to saved box");
        clickButton(context,"Cor: Menta");
        check(store.get().profile().palette()==HudProfile.Palette.VIOLET,"Palette did not update");
        // Direct selection in the element list exposes RGB inputs without leaving the editor.
        clickButton(context,"Título");
        context.runOnClient(client->{
            var fields=client.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
            fields.get(0).setValue("#F25A42");fields.get(1).setValue("#163D64");
        });
        var colors=store.get().profile().colors();
        check(colors.override(HudProfile.Element.TITLE,false)==0xFFF25A42,"Custom element foreground was not saved");
        check(colors.override(HudProfile.Element.TITLE,true)==0xFF163D64,"Custom element background was not saved");
        context.takeScreenshot("spotify-rgb-colors");
        clickButton(context,"Capa");
        context.runOnClient(client->{
            var fields=client.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
            fields.get(0).setValue("#112233");
        });
        check(store.get().profile().colors().override(HudProfile.Element.COVER,false)==0xFF112233,"Inline selector did not change cover");
        check(store.get().profile().colors().override(HudProfile.Element.TITLE,false)==0xFFF25A42,"Editing cover overwrote title color");
        clickButton(context,"Título");
        context.runOnClient(client->{
            var fields=client.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
            check(fields.get(0).getValue().equals("#F25A42"),"Inline editor did not restore selected color");
        });

        var preview=context.computeOnClient(client->((HudStudioScreen)client.screen).preview());
        var title=preview.template().rect(HudProfile.Element.TITLE);
        var old=preview.template().box(HudProfile.Element.TITLE);
        double tx=preview.x()+(title.x()+5)*preview.scale(),ty=preview.y()+(title.y()+3)*preview.scale();
        cursor(context,tx,ty);context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);context.waitTick();
        cursor(context,tx-5,ty);context.waitTicks(2);context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);context.waitTick();
        var moved=PanelLayout.template(store.get().profile()).box(HudProfile.Element.TITLE);
        check(!old.equals(moved),"Element movement did not persist");
        preview=context.computeOnClient(client->((HudStudioScreen)client.screen).preview());
        var selected=preview.template().rect(HudProfile.Element.TITLE);
        double rx=preview.x()+(selected.x()+selected.w()-2)*preview.scale(),ry=preview.y()+(selected.y()+selected.h()-2)*preview.scale();
        cursor(context,rx,ry);context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);context.waitTick();
        cursor(context,rx-20,ry-2);context.waitTicks(2);context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);context.waitTick();
        check(PanelLayout.template(store.get().profile()).box(HudProfile.Element.TITLE).w()<moved.w(),"Element resize did not persist");
        context.takeScreenshot("spotify-custom-editor");
        clickButton(context,"Perfis");
        context.waitForScreen(HudProfilesScreen.class);
        clickButton(context,"Novo perfil");
        check(store.get().hudProfiles().profiles().size()==2,"New profile not created");
        // Real EditBox values flow via responders to persistent metadata.
        context.runOnClient(client->{
            var fields=client.screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
            fields.get(0).setValue("Fixture custom");fields.get(1).setValue("★");
        });
        check(store.get().profile().name().equals("Fixture custom")&&store.get().profile().emoji().equals("★"),"Profile metadata not saved");
        clickButton(context,"Copiar JSON");
        var copied=context.computeOnClient(client->client.keyboardHandler.getClipboard());
        var parsed=HudProfileJson.importProfile(copied);
        check(parsed.name().equals("Fixture custom"),"Export missing profile metadata");
        clickButton(context,"Colar JSON");
        check(store.get().hudProfiles().profiles().size()==3,"Clipboard import did not create a profile");
        var imported=store.get().profile().id();
        context.takeScreenshot("spotify-profiles");
        context.runOnClient(client->client.keyboardHandler.setClipboard("{}"));
        clickButton(context,"Colar JSON");
        check(store.get().hudProfiles().profiles().size()==3,"Invalid JSON altered collection");
        clickButton(context,"Excluir perfil");
        context.waitForScreen(net.minecraft.client.gui.screens.ConfirmScreen.class);
        context.takeScreenshot("spotify-delete-confirmation");
        clickButton(context,Component.translatable("gui.no").getString());
        context.waitForScreen(HudProfilesScreen.class);
        check(store.get().profile().id().equals(imported),"Cancel deleted profile");
        clickButton(context,"Excluir perfil");
        context.waitForScreen(net.minecraft.client.gui.screens.ConfirmScreen.class);
        clickButton(context,Component.translatable("gui.yes").getString());
        context.waitForScreen(HudProfilesScreen.class);
        check(store.get().hudProfiles().profiles().size()==2&&store.get().hudProfiles().profiles().stream().noneMatch(p->p.id().equals(imported)),"Confirmed delete failed");
        clickButton(context,"Voltar ao editor");
        context.waitForScreen(HudStudioScreen.class);
        clickButton(context,"Concluir");
        context.waitForScreen(HudEditorScreen.class);
        context.runOnClient(client->store.update(p->original));
    }

    private static void acknowledgeHotbarInput(ClientGameTestContext context,TestSingleplayerContext world) {
        int serverSlot=world.getServer().computeOnServer(server->server.getPlayerList().getPlayers().getFirst().getInventory().getSelectedSlot());
        int clientSlot=context.computeOnClient(client->client.player.getInventory().getSelectedSlot());
        int target=(serverSlot+1)%9;
        if(target==clientSlot)target=(target+1)%9;
        final int expected=target;
        context.getInput().pressKey(GLFW.GLFW_KEY_1+expected);
        context.waitFor(client->client.player.getInventory().getSelectedSlot()==expected,200);
        long deadline=System.nanoTime()+35_000_000_000L;
        int actual;
        do {
            actual=world.getServer().computeOnServer(server->server.getPlayerList().getPlayers().getFirst().getInventory().getSelectedSlot());
            if(actual==expected)return;
            context.waitTicks(2);
            try{Thread.sleep(20);}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new AssertionError(ex);}
        }while(System.nanoTime()<deadline);
        throw new AssertionError("Hotbar packet not acknowledged: expected "+expected+", got "+actual);
    }

    private static void testChestClicks(ClientGameTestContext context, TestSingleplayerContext world) {
        double[] slots = context.computeOnClient(client -> {
            var screen = (ContainerScreen) client.screen;
            var first = screen.getMenu().slots.getFirst();
            var second = screen.getMenu().slots.get(1);
            try {
                var left = AbstractContainerScreen.class.getDeclaredField("leftPos");
                var top = AbstractContainerScreen.class.getDeclaredField("topPos");
                left.setAccessible(true); top.setAccessible(true);
                return new double[]{left.getInt(screen) + first.x + 8.0, top.getInt(screen) + first.y + 8.0,
                        left.getInt(screen) + second.x + 8.0, top.getInt(screen) + second.y + 8.0};
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        var p = SpotifyModClient.preferences().get();
        var place = context.computeOnClient(client -> PanelLayout.place(p.profile(), p.hudPosition(),
                client.screen.width, client.screen.height));
        check(!place.contains(slots[0], slots[1]) && !place.contains(slots[2], slots[3]), "Chest slots must be outside fixture panel");
        context.waitFor(client -> ((ContainerScreen) client.screen).getMenu().slots.getFirst().getItem().getCount() == 3, 200);
        waitForServerChest(context,world,0,3,0,"Chest fixture was not acknowledged before pickup");
        cursor(context, slots[0], slots[1]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitFor(client -> ((ContainerScreen) client.screen).getMenu().getCarried().getCount() == 3, 200);
        waitForServerChest(context,world,3,0,0,"Initial pickup not acknowledged by server");
        clickLyrics(context, false);
        context.runOnClient(client -> check(((ContainerScreen) client.screen).getMenu().getCarried().getCount() == 3,
                "Overlay click passed through and moved/dropped a carried stack"));
        check(SpotifyModClient.preferences().get().lyricsEnabled(), "Transport activated while carrying an item");
        waitForServerChest(context,world,3,0,0,"Overlay affected authoritative chest state");
        context.takeScreenshot("spotify-chest-carrying");
        // Use a different empty slot: clicking the same slot immediately is vanilla's
        // double-click collect gesture, not a deterministic place-item operation.
        cursor(context, slots[2], slots[3]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitFor(client -> {
            var menu = ((ContainerScreen) client.screen).getMenu();
            return menu.getCarried().isEmpty() && menu.slots.get(1).getItem().getCount() == 3;
        }, 200);
        waitForServerChest(context,world,0,0,3,"Authoritative server did not preserve all three items");
    }

    /** Software-rendered CI can run client ticks much faster than the integrated server.
     * Wait for the actual authoritative packet effect, not just a quickly elapsed client tick count.
     * Check the server at every stage, rather than weakening the inventory assertion. */
    private static void waitForServerChest(ClientGameTestContext context,TestSingleplayerContext world,
                                           int carried,int slot0,int slot1,String message) {
        long deadline=System.nanoTime()+35_000_000_000L;
        List<Integer> actual=List.of();
        int expectedMenu=context.computeOnClient(client->((ContainerScreen)client.screen).getMenu().containerId);
        do {
            actual=world.getServer().computeOnServer(server->{
                var menu=server.getPlayerList().getPlayers().getFirst().containerMenu;
                return List.of(menu.containerId,menu.getCarried().getCount(),menu.slots.getFirst().getItem().getCount(),menu.slots.get(1).getItem().getCount());
            });
            if(actual.equals(List.of(expectedMenu,carried,slot0,slot1)))return;
            context.waitTicks(2);
            // Yield the test driver so the server's real-time packet/tick loop gets a turn.
            try{Thread.sleep(20);}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new AssertionError(ex);}
        }while(System.nanoTime()<deadline);
        throw new AssertionError(message+": expected menu/carried/slot0/slot1 "+List.of(expectedMenu,carried,slot0,slot1)+", got "+actual);
    }

    private static void testSharedUi(ClientGameTestContext context) {
        var oldScale=context.computeOnClient(client->client.options.guiScale().get());
        context.runOnClient(client->client.options.guiScale().set(2));
        var clicks=new java.util.concurrent.atomic.AtomicInteger();
        var preview=new com.saymuc.spotifymod.ui.screens.ComponentPreview(clicks::incrementAndGet);
        context.setScreen(()->new com.saymuc.spotifymod.ui.platform.FabricUiHost(null,preview.root,
                com.saymuc.spotifymod.ui.theme.Theme.DEFAULT,1));
        context.waitForScreen(com.saymuc.spotifymod.ui.platform.FabricUiHost.class);
        cursor(context,1,1);
        var catalogueProbe=context.computeOnClient(client->((com.saymuc.spotifymod.ui.platform.FabricUiHost)client.screen).beginFrameProbe());
        context.waitTicks(12);
        context.takeScreenshot("spotify-sui-catalogue");
        context.runOnClient(client->{check(catalogueProbe.count()>0,"catalogue frame timing missing");System.out.println(catalogueProbe.summary("Fabric catalogue"));});
        // Real GLFW interaction, shared coordinates, physical release activates once.
        var r=context.computeOnClient(client->preview.action.bounds());
        cursor(context,r.x+r.width/2.0,r.y+r.height/2.0);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTick();
        check(clicks.get()==1,"SUI real click must activate exactly once");
        context.getInput().pressKey(GLFW.GLFW_KEY_TAB);
        context.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        // Focus has moved away from the action. Enter cannot repeat the click.
        check(clicks.get()==1,"SUI tab focus did not advance");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitForScreen(null);
        // Opt-in production hosts: use the existing offline metadata/texture fixture,
        // then restore the classic feature flag before other regression tests run.
        try{
            context.runOnClient(client->{System.setProperty("spotify.ui.sharedPlayer","true");installFixture();client.setScreen(SharedMusicPlayerScreen.forWorld());});
            context.waitForScreen(SharedMusicPlayerScreen.class);
            var playerProbe=context.computeOnClient(client->((SharedMusicPlayerScreen)client.screen).beginFrameProbe());
            context.waitTicks(12);
            context.takeScreenshot("spotify-sui-player");
            context.runOnClient(client->{check(playerProbe.count()>0,"player frame timing missing");System.out.println(playerProbe.summary("Fabric player"));});
            clickButton(context,"Configurações");context.waitForScreen(SharedMusicSettingsScreen.class);
            context.takeScreenshot("spotify-sui-settings");
            context.getInput().pressKey(GLFW.GLFW_KEY_TAB);context.getInput().typeChars("studio");
            clickButton(context,"HUD Studio");context.waitForScreen(SharedMusicHudScreen.class);
            context.takeScreenshot("spotify-sui-hud");
            context.runOnClient(client->client.setScreen(new SharedMusicElementScreen(client.screen)));
            context.waitForScreen(SharedMusicElementScreen.class);
            context.takeScreenshot("spotify-sui-hud-elements");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitForScreen(SharedMusicHudScreen.class);
            context.runOnClient(client->client.setScreen(new SharedMusicKeysScreen(client.screen)));
            context.waitForScreen(SharedMusicKeysScreen.class);
            context.takeScreenshot("spotify-sui-keys");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitForScreen(SharedMusicHudScreen.class);
            context.runOnClient(client->client.setScreen(new SharedMusicLoginScreen(client.screen,"https://example.invalid/offline-fixture")));
            context.waitForScreen(SharedMusicLoginScreen.class);
            cursor(context,1,1);context.takeScreenshot("spotify-sui-login");
            context.runOnClient(client->client.setScreen(new MusicReportScreen(client.screen)));
            context.waitForScreen(MusicReportScreen.class);
            context.takeScreenshot("spotify-sui-report");
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitForScreen(SharedMusicLoginScreen.class);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitForScreen(SharedMusicHudScreen.class);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitForScreen(SharedMusicSettingsScreen.class);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitForScreen(SharedMusicPlayerScreen.class);
            context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);context.waitForScreen(null);
        }finally{
            context.runOnClient(client->{client.setScreen(null);System.clearProperty("spotify.ui.sharedPlayer");SharedMusicPlayerScreen.resetWorld();clearFixture();client.options.guiScale().set(oldScale);});
        }
    }

    private static com.saymuc.spotifymod.ui.components.Button sharedButton(com.saymuc.spotifymod.ui.core.UiNode node,String label) {
        if(!node.visible()||!node.enabled())return null;
        if(node instanceof com.saymuc.spotifymod.ui.components.Button b&&b.label().equals(label)&&b.focusable()&&!b.bounds().empty())return b;
        for(var child:node.children()){var found=sharedButton(child,label);if(found!=null)return found;}
        return null;
    }

    private static void clickButton(ClientGameTestContext context, String label) {
        context.waitFor(client->!(client.screen instanceof com.saymuc.spotifymod.ui.platform.FabricUiHost rooms)||sharedButton(rooms.root(),label)!=null,120);
        double[] pos = context.computeOnClient(client -> {
            if(client.screen instanceof com.saymuc.spotifymod.ui.platform.FabricUiHost rooms){
                var button=sharedButton(rooms.root(),label);var r=button.bounds();
                return new double[]{r.x+r.width/2.0,r.y+r.height/2.0};
            }
            Button button = client.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b -> b.getMessage().getString().equals(label)).findFirst().orElseThrow();
            return new double[]{button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0};
        });
        cursor(context, pos[0], pos[1]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static void clickLyrics(ClientGameTestContext context, boolean hud) {
        var p = SpotifyModClient.preferences().get();
        var place = context.computeOnClient(client -> PanelLayout.place(p.profile(), p.hudPosition(), client.screen.width, client.screen.height));
        var button = place.template().control(5);
        cursor(context, place.x() + (button.x() + button.w() / 2.0) * place.scale(),
                place.y() + (button.y() + button.h() / 2.0) * place.scale());
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static void dragPanel(ClientGameTestContext context, boolean hud, double x, double y) {
        var store = SpotifyModClient.preferences();
        var before = store.get();
        var initial = hud ? before.hudPosition() : before.screenPosition();
        PanelLayout.Placement panel = context.computeOnClient(client -> PanelLayout.place(before.profile(), initial, client.screen.width, client.screen.height));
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
        check(store.get().screenPosition().equals(store.get().hudPosition()), "HUD and screen positions diverged");
    }

    private static void cursor(ClientGameTestContext context, double x, double y) {
        double[] raw = context.computeOnClient(client -> new double[]{
                x * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
                y * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()});
        context.getInput().setCursorPos(raw[0], raw[1]);
        context.waitTick();
    }

    private static final String URI = "spotify:track:fixture";

    private static void installFixture() {
        state().set(PlaybackState.EMPTY.withTrack(URI, "Fixture track", "Offline artist",
                "Test album", 180000, "fixture").withPosition(42000).withPlaying(true).withVolume(35));
        ((Playhead) field("playhead")).anchor(42000, System.nanoTime());
        // Fill the actual texture cache with a generated, non-musical cover; no remote fetch.
        try {
            BufferedImage cover = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
                int color = ((40 + x * 2) << 16) | ((80 + y * 2) << 8) | (120 + (x + y) / 4);
                cover.setRGB(x, y, color);
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(cover, "png", png);
            CoverTextures.put(URI, png.toByteArray());
            check(CoverTextures.get(URI) != null, "Fixture cover did not register as a texture");
        } catch (Exception e) { throw new AssertionError(e); }

        // Prime the same request state production uses, so rendering synchronized test lyrics
        // does not contact LRCLIB.
        @SuppressWarnings("unchecked") var cache=(TrackCache<Lyrics>)field("lyricCache");
        long now=System.nanoTime();
        var ticket=cache.begin(URI,now);
        var fixture=new Lyrics(URI, false, List.of(new Lyrics.Line(0, "First fixture line"),
                new Lyrics.Line(40000, "Synchronized test lyric with a long line that must remain readable even in compact mode"), new Lyrics.Line(80000, "Next fixture line")));
        check(ticket!=null&&cache.complete(ticket,fixture,false,now),"Could not seed lyrics fixture");
        lyrics().set(fixture);
    }

    private static void clearFixture() {
        state().set(PlaybackState.EMPTY);
        lyrics().set(Lyrics.NONE);
        ((TrackCache<?>) field("lyricCache")).clear();
        ((Playhead) field("playhead")).reset();
    }

    @SuppressWarnings("unchecked")
    private static AtomicReference<PlaybackState> state() { return (AtomicReference<PlaybackState>) field("state"); }
    @SuppressWarnings("unchecked")
    private static AtomicReference<Lyrics> lyrics() { return (AtomicReference<Lyrics>) field("lyrics"); }

    private static Object screenField(Object screen,String name,Object value) {
        try {
            var f=SpotifyScreen.class.getDeclaredField(name);f.setAccessible(true);
            if(value!=null)f.set(screen,value);
            return f.get(screen);
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
    }
    private static Object field(String name) {
        try {
            // Test-only injection, so production code has no test backdoor and no credentials.
            var field = SpotifyService.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(SpotifyModClient.spotify());
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}

