package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.screens.settings.SettingsScreen;
import com.saymuc.spotifymod.ui.screens.settings.SettingsView;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class SharedMusicSettingsScreen extends FabricUiHost {
    private final SettingsScreen view;
    static Screen select(Screen parent){return Boolean.getBoolean("spotify.ui.sharedPlayer")?new SharedMusicSettingsScreen(parent):new SpotifySettingsScreen(parent);}
    SharedMusicSettingsScreen(Screen parent){this(parent,new SettingsScreen(new SettingsUiBinding(SpotifyModClient.preferences(),SpotifyModClient.spotify(),SharedMusicSettingsScreen::navigate)));}
    private SharedMusicSettingsScreen(Screen parent,SettingsScreen view){super(parent,view,Theme.DEFAULT,1);this.view=view;}
    private static void navigate(SettingsView.Action action){
        Minecraft mc=Minecraft.getInstance();Screen current=mc.screen;
        switch(action){
            case FORMAT,STUDIO,PROFILES -> mc.setScreen(new SharedMusicHudScreen(current));
            case POSITION -> mc.setScreen(new HudEditorScreen(current));
            case KEYS -> mc.setScreen(new SharedMusicKeysScreen(current));
            case UPDATES -> mc.setScreen(new MusicUpdatesScreen(current));
            case REPORT -> mc.setScreen(new MusicReportScreen(current));
            case RECONNECT -> SpotifyModClient.reconnectFromSettings(current);
            case CLOSE -> current.onClose();
            default -> {}
        }
    }
    @Override public void tick(){view.update();}
    @Override public void onClose(){view.save();super.onClose();}
}
