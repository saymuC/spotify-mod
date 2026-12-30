package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.screens.player.PlayerScreen;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ResourceLocation;
import java.util.*;

/** Forge host of the same presentation; static session is discarded at world exit. */
final class SharedLegacyPlayerScreen extends ForgeUiHost {
    private static Session world;
    private static final class Session {
        final PlayerUiBinding binding;
        final PlayerScreen view;
        Session(){
            binding=new PlayerUiBinding(ForgeSpotifyMod.service(),ForgeSpotifyMod.prefs(),SharedLegacyPlayerScreen::login,
                    ()->PartyClient.get().open(Minecraft.getMinecraft().currentScreen),
                    ()->Minecraft.getMinecraft().displayGuiScreen(new SharedLegacySettingsScreen(Minecraft.getMinecraft().currentScreen)),
                    ()->{var current=Minecraft.getMinecraft().currentScreen;if(current instanceof SharedLegacyPlayerScreen screen)screen.back();});
            view=new PlayerScreen(binding,binding.state());
        }
    }
    private final Session session;
    private final GuiScreen parent;
    private final Map<String,ResourceLocation> textures=new HashMap<>();
    static GuiScreen select(GuiScreen parent){
        if(!Boolean.getBoolean("spotify.ui.sharedPlayer"))return new LegacyPlayerScreen(parent);
        if(world==null)world=new Session();
        return new SharedLegacyPlayerScreen(parent,world);
    }
    static void resetWorld(){if(world!=null)world.view.reset();world=null;}
    private SharedLegacyPlayerScreen(GuiScreen parent,Session s){super(parent,s.view,Theme.DEFAULT,1);this.parent=parent;session=s;}
    private void back(){Minecraft.getMinecraft().displayGuiScreen(parent);}
    private static void login(){
        Minecraft mc=Minecraft.getMinecraft();GuiScreen parent=mc.currentScreen;
        ForgeSpotifyMod.service().login(url->mc.displayGuiScreen(new LegacyPlayerScreen.LegacyLoginScreen(parent,url)),ex->{
            if(mc.currentScreen instanceof LegacyPlayerScreen.LegacyLoginScreen)mc.displayGuiScreen(parent);
            ClientPlatform.get().notice(ex==null?"Conectado ao Spotify.":"Falha ao conectar ao Spotify.");
        });
    }
    @Override public void initGui(){session.view.update(session.binding.state());session.view.resume();super.initGui();}
    @Override public void updateScreen(){
        session.view.update(session.binding.state());List<String> keys=session.view.visibleCovers();session.binding.prepareCovers(keys);
        textures.clear();for(String key:keys){ResourceLocation id=ForgeCovers.get(key);if(id!=null)textures.put(key,id);}
    }
    @Override protected Map<String,ResourceLocation> images(){return textures;}
    @Override public void onGuiClosed(){session.view.suspend();textures.clear();super.onGuiClosed();}
}
