package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class MusicReportScreen extends FabricUiHost {
    MusicReportScreen(Screen parent){
        super(parent,ErrorReportClient.view(()->Minecraft.getInstance().setScreen(parent),s->Theme.playerMenu()==Theme.CLASSIC_MENU?Minecraft.getInstance().font.width(s.replace('§','?')):com.saymuc.spotifymod.ui.typography.SharedFont.width(s,Theme.DEFAULT.body)),Theme.playerMenu(),1);
    }
}
