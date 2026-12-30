package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class MusicReportScreen extends FabricUiHost {
    MusicReportScreen(Screen parent){
        super(parent,ErrorReportClient.view(()->Minecraft.getInstance().setScreen(parent)),Theme.DEFAULT,1);
    }
}
