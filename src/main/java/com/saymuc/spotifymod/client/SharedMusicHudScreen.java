package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.screens.hud.HudAppearanceScreen;
import com.saymuc.spotifymod.ui.screens.hud.HudAppearanceView;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class SharedMusicHudScreen extends FabricUiHost {
    private final HudAppearanceScreen view;
    SharedMusicHudScreen(Screen parent){this(parent,new HudAppearanceScreen(new HudAppearanceBinding(
        SpotifyModClient.preferences(),SharedMusicHudScreen::navigate,()->Minecraft.getInstance().keyboardHandler.getClipboard(),
        value->Minecraft.getInstance().keyboardHandler.setClipboard(value),key->SpotifyKeys.shortLabel(SpotifyKeys.Action.valueOf(key)))));}
    private SharedMusicHudScreen(Screen parent,HudAppearanceScreen view){super(parent,view,Theme.DEFAULT,1);this.view=view;}
    private static void navigate(HudAppearanceView.Action action){
        Minecraft mc=Minecraft.getInstance();Screen current=mc.screen;
        switch(action){
            case EDIT -> mc.setScreen(new SharedMusicElementScreen(current));
            case POSITION -> mc.setScreen(new HudEditorScreen(current));
            case CLOSE -> current.onClose();
            default -> {}
        }
    }
    @Override protected void init(){view.refresh();super.init();}
    @Override public void tick(){view.refresh();}
}
