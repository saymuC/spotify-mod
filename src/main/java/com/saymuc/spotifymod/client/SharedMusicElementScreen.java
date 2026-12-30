package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.screens.hud.HudElementScreen;
import com.saymuc.spotifymod.ui.screens.hud.HudElementView.Action;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class SharedMusicElementScreen extends FabricUiHost {
    private final HudElementScreen view;
    SharedMusicElementScreen(Screen parent){this(parent,new HudElementScreen(new HudElementBinding(
        SpotifyModClient.preferences(),action->{
            var mc=Minecraft.getInstance();
            if(action==Action.CLASSIC)mc.setScreen(new HudStudioScreen(mc.screen));
            else if(action==Action.CLOSE)mc.setScreen(parent);
        },key->SpotifyKeys.shortLabel(SpotifyKeys.Action.valueOf(key)))));}
    private SharedMusicElementScreen(Screen parent,HudElementScreen view){super(parent,view,Theme.DEFAULT,1);this.view=view;}
    @Override protected void init(){view.reload();super.init();}
}
