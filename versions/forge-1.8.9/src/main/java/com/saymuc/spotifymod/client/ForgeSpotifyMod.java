package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiEditSign;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Forge entry point: all state lives in the shared core; only events and graphics differ. */
@Mod(modid="spotify-mod",name="Spotify Mod",useMetadata=true,clientSideOnly=true,
        acceptedMinecraftVersions="[1.8.9]",acceptableRemoteVersions="*")
public final class ForgeSpotifyMod {
    private static final java.util.concurrent.atomic.AtomicReference<Runnable> NEXT_SCREEN=new java.util.concurrent.atomic.AtomicReference<>();
    static void openNextTick(Runnable action){NEXT_SCREEN.set(action);}
    private static PreferencesStore prefs;
    private static SpotifyService service;
    private final HudRenderer renderer=new HudRenderer();
    private PanelPointer pointer=new PanelPointer();
    private PanelResize resize;
    private GuiScreen previousScreen;
    private boolean wasInWorld;
    private Object previousConnection;
    private static final int ROOMS_BUTTON=0x53504F;
    static PreferencesStore prefs(){return prefs;}
    static SpotifyService service(){return service;}
    @Mod.EventHandler public void init(FMLInitializationEvent event){
        ForgeClientPlatform.initializeLogger();
        ClientPlatform.install(new ForgeClientPlatform());
        var dir=ClientPlatform.get().configDir().resolve("spotify-mod");
        prefs=new PreferencesStore(dir.resolve("config.json"),e->{com.saymuc.spotifymod.report.ReportDiagnostics.record(com.saymuc.spotifymod.report.ReportPayload.Event.CONFIG,e);CoreLog.LOGGER.warn("Config save failed",e);});
        service=new SpotifyService(dir.toFile(),prefs::get);
        ForgeKeys.register();LegacyCommands.register();
        MinecraftForge.EVENT_BUS.register(this);
        FMLCommonHandler.instance().bus().register(this);
        Runtime.getRuntime().addShutdownHook(new Thread(()->{PartyClient.get().shutdown();service.close();prefs.close();},"spotify-shutdown"));
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getMinecraft();boolean world=ClientPlatform.get().inWorld();
        Object connection=world?mc.getNetHandler():null;
        if(world!=wasInWorld||world&&connection!=previousConnection){
            if(wasInWorld){PartyClient.get().reset();service.close();LegacyPlayerScreen.resetWorld();SharedLegacyPlayerScreen.resetWorld();ForgeCovers.clear();ForgeClientPlatform.clearNotice();}
            if(world){PartyClient.get().reset();service.loginStored(e->{if(e!=null)ClientPlatform.get().notice("Falha ao conectar.");});}
            wasInWorld=world;previousConnection=connection;
        }
        if(mc.currentScreen!=previousScreen){commitPointer();previousScreen=mc.currentScreen;}
        Runnable screenAction=NEXT_SCREEN.getAndSet(null);
        if(!world)return;
        if(screenAction!=null)screenAction.run();
        service.tick();PartyClient.get().tick();ErrorReportClient.notice();UpdateClient.tick();
        var notice=service.pollConnectionNotice();if(notice!=null)ClientPlatform.get().notice(switch(notice){
            case CONNECTING->"Conectando ao Spotify...";case CONNECTED->"Conectado: "+service.displayName();
            case RETRYING,RECONNECTING,STILL_RECONNECTING->"Conexão instável. Reconectando...";
            case RESTORED->"Conexão restabelecida.";case FAILED->"Falha ao conectar. Use Reconectar.";
        });
        boolean full=mc.currentScreen instanceof LegacyPlayerScreen||mc.currentScreen instanceof SharedLegacyPlayerScreen;
        if(full||visible(mc.currentScreen)){service.ensureCover();if(full||prefs.get().lyricsEnabled())service.ensureLyrics();}
    }
    private boolean visible(GuiScreen screen){
        if(!wasInWorld||Minecraft.getMinecraft().gameSettings.hideGUI&&screen==null)return false;
        var p=prefs.get();
        if(screen instanceof LegacyPositionScreen)return service.playerMenusAllowed();
        if(screen==null||screen instanceof GuiChat)return p.hudEnabled()&&!service.viewState().uri().isEmpty();
        return p.screenPlayerEnabled()&&service.playerMenusAllowed()&&!(screen instanceof LegacyScreen)&&
                (screen instanceof GuiContainer||screen instanceof GuiIngameMenu||screen instanceof GuiEditSign||screen instanceof GuiScreenBook);
    }
    @SubscribeEvent public void pauseMenu(GuiScreenEvent.InitGuiEvent.Post event){
        if(!(event.gui instanceof GuiIngameMenu)||!ClientPlatform.get().inWorld())return;
        int w=150,x=Math.max(4,event.gui.width/2-w/2);
        for(int y=event.gui.height-24;y>=4;y-=22){
            final int candidate=y;
            if(event.buttonList.stream().noneMatch(b->b.xPosition<x+w&&b.xPosition+b.getButtonWidth()>x&&b.yPosition<candidate+20&&b.yPosition+20>candidate)){
                event.buttonList.add(new GuiButton(ROOMS_BUTTON,x,y,w,20,"Salas de música"));break;
            }
        }
    }
    @SubscribeEvent public void pauseAction(GuiScreenEvent.ActionPerformedEvent.Pre event){
        if(event.gui instanceof GuiIngameMenu&&event.button.id==ROOMS_BUTTON){event.setCanceled(true);PartyClient.get().open(event.gui);}
    }
    @SubscribeEvent public void hud(RenderGameOverlayEvent.Post event){
        if(event.type!=RenderGameOverlayEvent.ElementType.ALL||!wasInWorld||Minecraft.getMinecraft().currentScreen!=null)return;
        var sr=new ScaledResolution(Minecraft.getMinecraft());
        if(visible(null))draw(sr.getScaledWidth(),sr.getScaledHeight(),false,false,-1,-1);
        if(!Minecraft.getMinecraft().gameSettings.hideGUI)ForgeClientPlatform.drawNotice(sr.getScaledWidth());
    }
    @SubscribeEvent public void gui(GuiScreenEvent.DrawScreenEvent.Post event){
        if(visible(event.gui))draw(event.gui.width,event.gui.height,!(event.gui instanceof GuiChat),event.gui instanceof LegacyPositionScreen,event.mouseX,event.mouseY);
        if(wasInWorld)ForgeClientPlatform.drawNotice(event.gui.width);
    }
    static HudRenderer.View view(){return new HudRenderer.View(service.viewState(),service.lyrics(),service.viewPositionMs(),service.isConnected());}
    private void draw(int w,int h,boolean interactive,boolean editor,int x,int y){
        renderer.draw(ForgeCanvas.INSTANCE,placement(w,h),view(),prefs.get(),interactive,editor,editor,x,y);
    }
    private PanelLayout.Placement placement(int w,int h){
        var p=prefs.get();
        if(resize!=null){var r=resize.result();return PanelLayout.place(PanelLayout.template(p.profile()),r.scale(),r.position(),w,h);}
        return PanelLayout.place(p.profile(),pointer.preview(p.hudPosition()),w,h);
    }
    private void commitPointer(){
        if(resize!=null){var r=resize.result();resize=null;prefs.update(p->p.withProfile(p.profile().withScale(r.scale())).withPosition(true,r.position()));}
        var r=pointer.release(0);if(r.position()!=null)prefs.update(p->p.withPosition(true,r.position()));
        pointer=new PanelPointer();
    }
    @SubscribeEvent public void mouse(GuiScreenEvent.MouseInputEvent.Pre event){
        if(!visible(event.gui)||event.gui instanceof GuiChat)return;
        var mc=Minecraft.getMinecraft();
        int x=Mouse.getEventX()*event.gui.width/mc.displayWidth,y=event.gui.height-Mouse.getEventY()*event.gui.height/mc.displayHeight-1;
        int button=Mouse.getEventButton();var p=placement(event.gui.width,event.gui.height);
        if(button>=0&&!Mouse.getEventButtonState()){
            if(button==0&&resize!=null){
                event.setCanceled(true);commitPointer();
            }else{
                var released=pointer.release(button);
                if(released.position()!=null)prefs.update(v->v.withPosition(true,released.position()));
                if(released.consumed())event.setCanceled(true);
            }
            return;
        }
        if(button>=0&&Mouse.getEventButtonState()&&p.contains(x,y)){
            // Never steal mouse actions from a carried inventory stack.
            if(event.gui instanceof GuiContainer&&mc.thePlayer.inventory.getItemStack()!=null)return;
            if(button!=0){if(pointer.press(p,x,y,button,prefs.get().hudPosition()))event.setCanceled(true);return;}
            if(event.gui instanceof LegacyPositionScreen&&p.template().edit().contains(p.localX(x),p.localY(y))){
                mc.displayGuiScreen(new LegacyHudScreen(event.gui));event.setCanceled(true);return;
            }
            if(p.onResizeEdge(x,y)){resize=new PanelResize(p,x,y,prefs.get().hudPosition());event.setCanceled(true);return;}
            pointer.press(p,x,y,button,prefs.get().hudPosition());event.setCanceled(true);
            switch(p.action(x,y)){
                case PREVIOUS->service.previous();case TOGGLE->service.togglePlayback();case NEXT->service.next();
                case VOLUME_DOWN->service.adjustVolume(false);case VOLUME_UP->service.adjustVolume(true);
                case LYRICS->prefs.update(v->v.withLyrics(!v.lyricsEnabled()));
                case SEEK->service.seek((long)(p.seekFraction(x)*service.viewState().durationMs()));default->{}
            }
        }else if(button==-1&&Mouse.isButtonDown(0)){
            if(resize!=null){resize.drag(x,y,event.gui.width,event.gui.height);event.setCanceled(true);}
            else if(pointer.drag(p,x,y,0))event.setCanceled(true);
        }
    }
    @SubscribeEvent public void keys(InputEvent.KeyInputEvent event){
        if(Keyboard.getEventKeyState()&&!Keyboard.isRepeatEvent()&&Minecraft.getMinecraft().currentScreen==null)
            ForgeKeys.onPress(Keyboard.getEventKey(),false);
    }
    @SubscribeEvent public void gameplayMouse(InputEvent.MouseInputEvent event){
        int button=Mouse.getEventButton();
        if(button>=0&&Mouse.getEventButtonState()&&Minecraft.getMinecraft().currentScreen==null)
            ForgeKeys.onPress(button-100,false);
    }
    @SubscribeEvent public void screenKeys(GuiScreenEvent.KeyboardInputEvent.Pre event){
        if(Keyboard.getEventKeyState()&&!Keyboard.isRepeatEvent()&&!(event.gui instanceof GuiChat)&&
                !(event.gui instanceof GuiScreenBook)&&!(event.gui instanceof GuiEditSign)&&
                !(event.gui instanceof LegacyScreen screen&&screen.typing())&&
                !(event.gui instanceof com.saymuc.spotifymod.ui.platform.ForgeUiHost sui&&sui.typing())&&
                (event.gui instanceof LegacyPlayerScreen||event.gui instanceof SharedLegacyPlayerScreen||event.gui instanceof LegacyRoomsScreen||event.gui instanceof ClassicLegacyRoomsScreen||visible(event.gui)
                    ||event.gui instanceof GuiIngameMenu&&ForgeKeys.action(Keyboard.getEventKey())==ForgeKeys.Action.ROOMS)&&
                ForgeKeys.onPress(Keyboard.getEventKey(),true))event.setCanceled(true);
    }
}
