package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.components.Button;
import com.saymuc.spotifymod.ui.core.UiNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;

/** Test-only mod, excluded from the distribution. Runs in an actual offline Forge client. */
@Mod(modid="spotify-legacy-smoke",name="Spotify legacy fixture",version="1",clientSideOnly=true,
        dependencies="required-after:spotify-mod")
public final class LegacyClientSmoke {
    private static final String URI="fixture:local";
    private Minecraft mc;
    private int phase,delay,format;
    private boolean done;
    private final java.util.concurrent.atomic.AtomicInteger suiClicks=new java.util.concurrent.atomic.AtomicInteger();
    private com.saymuc.spotifymod.ui.screens.ComponentPreview sui;
    private com.saymuc.spotifymod.ui.render.FrameProbe probe;
    private static final int HUD_ACCENT=0x65D6A4;
    @Mod.EventHandler public void init(FMLInitializationEvent event){
        System.setProperty("spotify.update.offline","true");
        mc=Minecraft.getMinecraft();
        FMLCommonHandler.instance().bus().register(this);
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event){
        if(done||event.phase!=TickEvent.Phase.END||delay++<12)return;
        delay=0;
        try{advance();}catch(Throwable e){
            done=true;e.printStackTrace();
            try{Files.write(mc.mcDataDir.toPath().resolve("fixture-fail.txt"),e.toString().getBytes(StandardCharsets.UTF_8));}
            catch(Exception ignored){}
            mc.shutdown();
        }
    }
    @SuppressWarnings("unchecked")
    private void advance()throws Exception{
        if(phase==0){
            if(!(mc.currentScreen instanceof GuiMainMenu))return;
            mc.gameSettings.showInventoryAchievementHint=false;mc.gameSettings.renderDistanceChunks=2;mc.gameSettings.guiScale=2;mc.gameSettings.pauseOnLostFocus=false;
            mc.launchIntegratedServer("spotify-fixture","Spotify fixture",new WorldSettings(17L,WorldSettings.GameType.CREATIVE,false,false,WorldType.FLAT));
            phase++;return;
        }
        if(mc.theWorld==null||mc.thePlayer==null)return;
        if(phase==1){
            require(ForgeSpotifyMod.service()!=null,"production mod was not discovered");
            require(!ForgeSpotifyMod.service().isConnected(),"unexpected authenticated session");
            PartyClient.get().configureRelayFixture("", ""); // Never contact production from this offline fixture.
            require(Arrays.asList(mc.gameSettings.keyBindings).contains(ForgeKeys.Action.OPEN.mapping),"native keybind missing");
            ForgeSpotifyMod.prefs().update(p->PlayerPreferences.DEFAULT.withLyrics(true).withPosition(true,new PlayerPreferences.Position(0,0)));
            require(CoreLog.LOGGER.isInfoEnabled(),"private logger not configured");
            // The real LaunchWrapper classloader delegates org.apache.logging.* to its parent.
            Class<?> factory=Class.forName("com.saymuc.spotifymod.internal.org.slf4j.LoggerFactory");
            Object loggerFactory=factory.getMethod("getILoggerFactory").invoke(null);
            require(loggerFactory.getClass().getName().equals("com.saymuc.spotifymod.internal.org.apache.logging.slf4j.Log4jLoggerFactory"),
                "librespot SLF4J provider must resolve inside Forge, not fall back to NOP");
            require("4".equals(ForgeKeys.label(ForgeKeys.Action.PREVIOUS)),"compact numpad label");
            int originalKey=ForgeKeys.Action.VOLUME_DOWN.mapping.getKeyCode();
            ForgeKeys.Action.VOLUME_DOWN.mapping.setKeyCode(Keyboard.KEY_MINUS);
            require("-".equals(ForgeKeys.label(ForgeKeys.Action.VOLUME_DOWN))&&ForgeKeys.action(Keyboard.KEY_MINUS)==ForgeKeys.Action.VOLUME_DOWN,"ordinary punctuation binding");
            ForgeKeys.Action.VOLUME_DOWN.mapping.setKeyCode(originalKey);
            PlaybackState state=new PlaybackState(URI,"Fixture — título longo sem áudio","Artista fictício","",180000,30000,true,50,false,"");
            ((AtomicReference<PlaybackState>)field("state")).set(state);
            ((Playhead)field("playhead")).anchor(30000,System.nanoTime());
            TrackCache<Lyrics> cache=(TrackCache<Lyrics>)field("lyricCache");
            long now=System.nanoTime();
            require(cache.complete(cache.begin(URI,now),new Lyrics(URI,false,Collections.singletonList(new Lyrics.Line(0,"Letra de teste local")),false),false,now),"seed offline lyrics");
            BufferedImage cover=new BufferedImage(48,48,BufferedImage.TYPE_INT_ARGB);
            for(int y=0;y<48;y++)for(int x=0;x<48;x++)cover.setRGB(x,y,0xff000000|(x*5<<16)|(y*5<<8)|80);
            ByteArrayOutputStream data=new ByteArrayOutputStream();ImageIO.write(cover,"png",data);ForgeCovers.put(URI,data.toByteArray());
            require(ForgeCovers.has(URI),"fixture texture");
            require(ForgeKeys.onPress(Keyboard.KEY_O,false)&&mc.currentScreen instanceof LegacyPlayerScreen,"open key");
            phase++;return;
        }
        if(phase==2){shot("player");require(ForgeKeys.onPress(Keyboard.KEY_O,true)&&mc.currentScreen==null,"close key");
            setFormat(0);phase++;return;}
        if(phase==3){
            String name="hud-"+PlayerPreferences.Format.values()[format].name().toLowerCase(java.util.Locale.ROOT);
            if(format<=2)shotHud(name);else shot(name); // Simple uses the indicator, custom starts blank.
            if(++format<PlayerPreferences.Format.values().length){setFormat(format);return;}
            setFormat(0); // A blank custom layout cannot prove the overlay on container/menu screens.
            mc.displayGuiScreen(new GuiChat());phase++;return;
        }
        if(phase==4){shotHud("chat");mc.displayGuiScreen(new GuiInventory(mc.thePlayer));phase++;return;}
        if(phase==5){shotHud("inventory");mc.displayGuiScreen(new GuiIngameMenu());phase++;return;}
        if(phase==6){shotHud("pause");mc.displayGuiScreen(new LegacyHudScreen(null));phase++;return;}
        if(phase==7){shot("editor");mc.displayGuiScreen(new LegacySettingsScreen(null));phase++;return;}
        if(phase==8){shot("settings");ForgeKeys.onPress(Keyboard.KEY_F7,true);require(mc.currentScreen instanceof LegacyRoomsScreen,"rooms key");phase++;return;}
        if(phase==9){
            shot("rooms");require(!ForgeSpotifyMod.service().isConnected(),"fixture performed authentication");
            sui=new com.saymuc.spotifymod.ui.screens.ComponentPreview(suiClicks::incrementAndGet);
            mc.displayGuiScreen(new com.saymuc.spotifymod.ui.platform.ForgeUiHost(null,sui.root,
                    com.saymuc.spotifymod.ui.theme.Theme.DEFAULT,1));
            probe=((com.saymuc.spotifymod.ui.platform.ForgeUiHost)mc.currentScreen).beginFrameProbe();
            org.lwjgl.input.Mouse.setCursorPosition(2,mc.displayHeight-2);
            phase++;return;
        }
        if(phase==10){
            require(probe.count()>0,"catalogue frame timing missing");System.out.println(probe.summary("Forge catalogue"));
            shot("sui-catalogue");
            BufferedImage rendered=ImageIO.read(mc.mcDataDir.toPath().resolve("screenshots/spotify-sui-catalogue.png").toFile());
            int green=0;
            for(int y=0;y<rendered.getHeight();y++)for(int x=0;x<rendered.getWidth();x++)
                if((rendered.getRGB(x,y)&0xffffff)==0x1ed760)green++;
            require(green>=20,"SUI catalogue missing accent pixels");
            // Dispatch actual host methods with shared logical coordinates, not a backend mock.
            Object host=mc.currentScreen;
            com.saymuc.spotifymod.ui.layout.Rect b=sui.action.bounds();
            java.lang.reflect.Method down=host.getClass().getDeclaredMethod("mouseClicked",int.class,int.class,int.class);
            java.lang.reflect.Method up=host.getClass().getDeclaredMethod("mouseReleased",int.class,int.class,int.class);
            down.setAccessible(true);up.setAccessible(true);
            down.invoke(host,b.x+b.width/2,b.y+b.height/2,0);
            up.invoke(host,b.x+b.width/2,b.y+b.height/2,0);
            require(suiClicks.get()==1,"SUI host click did not dispatch once");
            System.setProperty("spotify.ui.sharedPlayer","true");
            mc.displayGuiScreen(SharedLegacyPlayerScreen.select(null));probe=((SharedLegacyPlayerScreen)mc.currentScreen).beginFrameProbe();phase++;return;
        }
        if(phase==11){
            require(mc.currentScreen instanceof SharedLegacyPlayerScreen,"shared player entry");
            require(probe.count()>0,"player frame timing missing");System.out.println(probe.summary("Forge player"));
            shot("sui-player");mc.displayGuiScreen(SharedLegacySettingsScreen.select(null));phase++;return;
        }
        if(phase==12){
            require(mc.currentScreen instanceof SharedLegacySettingsScreen,"shared settings entry");
            shot("sui-settings");mc.displayGuiScreen(new SharedLegacyHudScreen(null));phase++;return;
        }
        if(phase==13){
            require(mc.currentScreen instanceof SharedLegacyHudScreen,"shared HUD entry");
            shot("sui-hud");mc.displayGuiScreen(new SharedLegacyElementScreen(mc.currentScreen));phase++;return;
        }
        if(phase==14){
            require(mc.currentScreen instanceof SharedLegacyElementScreen,"shared element editor");
            shot("sui-hud-elements");mc.displayGuiScreen(new SharedLegacyKeysScreen(mc.currentScreen));phase++;return;
        }
        if(phase==15){
            require(mc.currentScreen instanceof SharedLegacyKeysScreen,"shared shortcuts editor");
            shot("sui-keys");mc.displayGuiScreen(new SharedLegacyLoginScreen(mc.currentScreen,"https://example.invalid/offline-fixture"));phase++;return;
        }
        if(phase==16){
            require(mc.currentScreen instanceof SharedLegacyLoginScreen,"shared authorization screen");
            shot("sui-login");mc.displayGuiScreen(new LegacyReportScreen(mc.currentScreen));phase++;return;
        }
        if(phase==17){
            require(mc.currentScreen instanceof LegacyReportScreen,"shared report screen");
            shot("sui-report");mc.displayGuiScreen(null);System.clearProperty("spotify.ui.sharedPlayer");SharedLegacyPlayerScreen.resetWorld();
            mc.displayGuiScreen(new LegacyUpdatesScreen(null));phase++;return;
        }
        if(phase==18){
            require(mc.currentScreen instanceof LegacyUpdatesScreen,"updates screen");
            UiNode root=((LegacyUpdatesScreen)mc.currentScreen).root();
            UiNode test=root.children().stream()
                .filter(n->n instanceof Button&&((Button)n).label().equals("Testar aviso"))
                .findFirst().orElseThrow(AssertionError::new);
            test.activate();
            Field notice=ForgeClientPlatform.class.getDeclaredField("notice");notice.setAccessible(true);
            require(((String)notice.get(null)).contains("simulação"),"update notice missing");
            phase++;return;
        }
        if(phase==19){
            shot("updates");mc.displayGuiScreen(null);
            Files.write(mc.mcDataDir.toPath().resolve("fixture-pass.txt"),"PASS: actual Forge client, offline world, HUD presets and framebuffer HUD pixels in inventory, chat and pause; editor, settings and rooms opened\n".getBytes(StandardCharsets.UTF_8));
            done=true;mc.shutdown();
        }
    }
    private void setFormat(int value){ForgeSpotifyMod.prefs().update(p->p.withAppearance(PlayerPreferences.Format.values()[value],PlayerPreferences.Size.MEDIUM));}
    private Object field(String name)throws Exception{Field f=SpotifyService.class.getDeclaredField(name);f.setAccessible(true);return f.get(ForgeSpotifyMod.service());}
    private void shot(String name){ScreenShotHelper.saveScreenshot(mc.mcDataDir,"spotify-"+name+".png",mc.displayWidth,mc.displayHeight,mc.getFramebuffer());}
    private void shotHud(String name)throws Exception{
        shot(name);
        BufferedImage image=ImageIO.read(mc.mcDataDir.toPath().resolve("screenshots/spotify-"+name+".png").toFile());
        int count=0;
        for(int y=0;y<image.getHeight()/2;y++)
            for(int x=0;x<image.getWidth()/2;x++)
                if((image.getRGB(x,y)&0xffffff)==HUD_ACCENT)count++;
        require(count>=20,"HUD accent absent from actual rendered framebuffer: "+name+" ("+count+" pixels)");
    }
    private static void require(boolean ok,String what){if(!ok)throw new AssertionError(what);}
}
