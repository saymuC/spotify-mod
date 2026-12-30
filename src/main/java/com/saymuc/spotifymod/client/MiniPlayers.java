package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.SpotifyMod;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.resources.Identifier;

/** One persistent anchor and appearance for gameplay and every supported screen. */
final class MiniPlayers {
    private static final MiniPlayerPanel HUD=new MiniPlayerPanel(), SCREEN=new MiniPlayerPanel();
    static void register(SpotifyService spotify,PreferencesStore store) {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(SpotifyMod.MOD_ID,"now_playing"),(graphics,tick)->{
            Minecraft client=Minecraft.getInstance();var prefs=store.get();
            if(!hudVisible(client,spotify,prefs))return;
            var p=PanelLayout.place(prefs.profile(),prefs.hudPosition(),graphics.guiWidth(),graphics.guiHeight());
            HUD.draw(graphics,p,spotify,prefs,false,false,-1,-1);
        });
        ScreenEvents.AFTER_INIT.register((client,screen,width,height)->{
            boolean editor=screen instanceof HudEditorScreen;
            if(screen instanceof SpotifyScreen||screen instanceof SharedMusicPlayerScreen) {
                SpotifyKeys.registerScreenTransport(client,screen,spotify,store,()->client.level!=null);
                return;
            }
            if(!editor&&!worldScreen(client,screen))return;
            if(!editor&&!(screen instanceof ChatScreen)&&!(screen instanceof BookEditScreen)&&!(screen instanceof AbstractSignEditScreen))
                SpotifyKeys.registerScreenTransport(client,screen,spotify,store,()->visible(client,screen,spotify,store.get()));
            PanelPointer pointer=new PanelPointer();
            PanelResize[] resizing={null};
            ScreenEvents.afterRender(screen).register((s,g,mx,my,delta)->{
                if(!visible(client,s,spotify,store.get()))return;
                var prefs=store.get();g.nextStratum();
                SCREEN.draw(g,place(prefs,pointer,resizing[0],s),spotify,prefs,!(s instanceof ChatScreen),editor,editor,mx,my);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s,event)->{
                if(s instanceof ChatScreen||!visible(client,s,spotify,store.get()))return true;
                boolean carrying=s instanceof AbstractContainerScreen<?> c&&!c.getMenu().getCarried().isEmpty();
                var prefs=store.get();var p=place(prefs,pointer,resizing[0],s);
                if(!p.contains(event.x(),event.y()))return true;
                if(event.button()==0&&!carrying) {
                    if(editor&&p.template().edit().contains(p.localX(event.x()),p.localY(event.y()))) {
                        client.setScreen(new HudStudioScreen(s));return false;
                    }
                    if(p.onResizeEdge(event.x(),event.y())) {
                        resizing[0]=new PanelResize(p,event.x(),event.y(),prefs.hudPosition());return false;
                    }
                }
                if(!pointer.press(p,event.x(),event.y(),event.button(),prefs.hudPosition()))return true;
                if(event.button()==0&&!carrying)perform(p,event.x(),event.y(),spotify,store);
                return false;
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s,event,dx,dy)->{
                if(event.button()==0&&resizing[0]!=null){resizing[0].drag(event.x(),event.y(),s.width,s.height);return false;}
                return !pointer.drag(place(store.get(),pointer,resizing[0],s),event.x(),event.y(),event.button());
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s,event)->{
                if(event.button()==0&&resizing[0]!=null){commitResize(store,resizing);return false;}
                var release=pointer.release(event.button());
                if(release.position()!=null)store.update(p->p.withPosition(true,release.position()));
                return !release.consumed();
            });
            ScreenEvents.remove(screen).register(s->{
                if(resizing[0]!=null)commitResize(store,resizing);
                var release=pointer.release(0);
                if(release.position()!=null)store.update(p->p.withPosition(true,release.position()));
            });
        });
    }
    private static void commitResize(PreferencesStore store,PanelResize[] resizing) {
        var result=resizing[0].result();resizing[0]=null;
        store.update(p->p.withProfile(p.profile().withScale(result.scale())).withPosition(true,result.position()));
    }
    private static void perform(PanelLayout.Placement p,double x,double y,SpotifyService spotify,PreferencesStore store) {
        switch(p.action(x,y)) {
            case PREVIOUS->spotify.previous();case TOGGLE->spotify.togglePlayback();case NEXT->spotify.next();
            case VOLUME_DOWN->spotify.adjustVolume(false);case VOLUME_UP->spotify.adjustVolume(true);
            case LYRICS->store.update(v->v.withLyrics(!v.lyricsEnabled()));
            case SEEK->spotify.seek((long)(p.seekFraction(x)*spotify.viewState().durationMs()));default->{}
        }
    }
    static boolean needsCover(Minecraft c,SpotifyService s,PlayerPreferences p) {
        return c.screen instanceof SpotifyScreen||c.screen instanceof SharedMusicPlayerScreen||c.screen instanceof HudStudioScreen||hudVisible(c,s,p)
                ||c.screen!=null&&visible(c,c.screen,s,p);
    }
    static boolean needsLyrics(Minecraft c,SpotifyService s,PlayerPreferences p) {
        return c.screen instanceof SpotifyScreen||c.screen instanceof SharedMusicPlayerScreen||p.lyricsEnabled()&&needsCover(c,s,p);
    }
    private static boolean hudVisible(Minecraft c,SpotifyService s,PlayerPreferences p) {
        return p.hudEnabled()&&c.level!=null&&c.screen==null&&!s.viewState().uri().isEmpty();
    }
    private static boolean visible(Minecraft c,Screen screen,SpotifyService s,PlayerPreferences p) {
        if(screen instanceof HudEditorScreen)return c.level!=null&&s.playerMenusAllowed();
        if(screen instanceof ChatScreen)return p.hudEnabled()&&c.level!=null&&!s.viewState().uri().isEmpty();
        return p.screenPlayerEnabled()&&worldScreen(c,screen)&&s.playerMenusAllowed();
    }
    private static boolean worldScreen(Minecraft c,Screen screen) {
        return c.level!=null&&!(screen instanceof SpotifyScreen||screen instanceof SharedMusicPlayerScreen)
                &&!(screen instanceof SharedMusicHudScreen)&&!(screen instanceof SharedMusicElementScreen)&&!(screen instanceof SharedMusicKeysScreen)&&!(screen instanceof SharedMusicSettingsScreen)&&!(screen instanceof SpotifySettingsScreen)&&!(screen instanceof SpotifyKeybindScreen)
                &&!(screen instanceof SpotifyLoginScreen)&&!(screen instanceof HudStudioScreen)
                &&(screen instanceof ChatScreen||screen instanceof PauseScreen||screen.isInGameUi()||screen instanceof AbstractContainerScreen<?>
                ||screen instanceof AbstractSignEditScreen||screen instanceof BookEditScreen||screen instanceof BookViewScreen);
    }
    private static PanelLayout.Placement place(PlayerPreferences prefs,PanelPointer pointer,PanelResize resize,Screen s) {
        if(resize!=null) {
            var r=resize.result();return PanelLayout.place(PanelLayout.template(prefs.profile()),r.scale(),r.position(),s.width,s.height);
        }
        return PanelLayout.place(prefs.profile(),pointer.preview(prefs.hudPosition()),s.width,s.height);
    }
}
