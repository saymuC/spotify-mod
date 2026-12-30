package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.screens.hud.HudElementScreen;
import com.saymuc.spotifymod.ui.screens.hud.HudElementView.Action;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

final class SharedLegacyElementScreen extends ForgeUiHost {
    private final HudElementScreen view;
    SharedLegacyElementScreen(GuiScreen parent){this(parent,new HudElementScreen(new HudElementBinding(
        ForgeSpotifyMod.prefs(),action->{
            var mc=Minecraft.getMinecraft();
            if(action==Action.CLASSIC)mc.displayGuiScreen(new LegacyHudScreen(mc.currentScreen));
            else if(action==Action.CLOSE)mc.displayGuiScreen(parent);
        },key->ForgeKeys.label(ForgeKeys.Action.valueOf(key)))));}
    private SharedLegacyElementScreen(GuiScreen parent,HudElementScreen view){super(parent,view,Theme.DEFAULT,1);this.view=view;}
    @Override public void initGui(){view.reload();super.initGui();}
}
