package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.screens.settings.SettingsScreen;
import com.saymuc.spotifymod.ui.screens.settings.SettingsView;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

final class SharedLegacySettingsScreen extends ForgeUiHost {
    private final SettingsScreen view;
    private final GuiScreen parent;
    static GuiScreen select(GuiScreen parent){return Boolean.getBoolean("spotify.ui.sharedPlayer")?new SharedLegacySettingsScreen(parent):new LegacySettingsScreen(parent);}
    SharedLegacySettingsScreen(GuiScreen parent){this(parent,new SettingsScreen(new SettingsUiBinding(ForgeSpotifyMod.prefs(),ForgeSpotifyMod.service(),SharedLegacySettingsScreen::navigate)));}
    private SharedLegacySettingsScreen(GuiScreen parent,SettingsScreen view){super(parent,view,Theme.DEFAULT,1);this.parent=parent;this.view=view;}
    private static void navigate(SettingsView.Action action){
        Minecraft mc=Minecraft.getMinecraft();GuiScreen current=mc.currentScreen;
        switch(action){
            case FORMAT,STUDIO,PROFILES -> mc.displayGuiScreen(new SharedLegacyHudScreen(current));
            case POSITION -> mc.displayGuiScreen(new LegacyPositionScreen(current));
            case KEYS -> mc.displayGuiScreen(new SharedLegacyKeysScreen(current));
            case UPDATES -> mc.displayGuiScreen(new LegacyUpdatesScreen(current));
            case REPORT -> mc.displayGuiScreen(new LegacyReportScreen(current));
            case RECONNECT -> {
                ForgeSpotifyMod.service().reconnect(url->mc.displayGuiScreen(new SharedLegacyLoginScreen(current,url)),ex->{
                    if(mc.currentScreen instanceof SharedLegacyLoginScreen)mc.displayGuiScreen(current);
                    ClientPlatform.get().notice(ex==null?"Reconectado.":"Falha ao reconectar.");
                });
            }
            case CLOSE -> {if(current instanceof SharedLegacySettingsScreen screen)mc.displayGuiScreen(screen.parent);}
            default -> {}
        }
    }
    @Override public void updateScreen(){view.update();}
    @Override public void onGuiClosed(){view.save();super.onGuiClosed();}
}
