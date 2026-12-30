package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.screens.hud.HudAppearanceScreen;
import com.saymuc.spotifymod.ui.screens.hud.HudAppearanceView;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

final class SharedLegacyHudScreen extends ForgeUiHost {
    private final HudAppearanceScreen view;
    private final GuiScreen parent;
    SharedLegacyHudScreen(GuiScreen parent){this(parent,new HudAppearanceScreen(new HudAppearanceBinding(
        ForgeSpotifyMod.prefs(),SharedLegacyHudScreen::navigate,GuiScreen::getClipboardString,GuiScreen::setClipboardString,key->ForgeKeys.label(ForgeKeys.Action.valueOf(key)))));}
    private SharedLegacyHudScreen(GuiScreen parent,HudAppearanceScreen view){super(parent,view,Theme.DEFAULT,1);this.view=view;this.parent=parent;}
    private static void navigate(HudAppearanceView.Action action){
        Minecraft mc=Minecraft.getMinecraft();GuiScreen current=mc.currentScreen;
        switch(action){
            case EDIT -> mc.displayGuiScreen(new SharedLegacyElementScreen(current));
            case POSITION -> mc.displayGuiScreen(new LegacyPositionScreen(current));
            case CLOSE -> {if(current instanceof SharedLegacyHudScreen screen)mc.displayGuiScreen(screen.parent);}
            default -> {}
        }
    }
    @Override public void initGui(){view.refresh();super.initGui();}
    @Override public void updateScreen(){view.refresh();}
}
