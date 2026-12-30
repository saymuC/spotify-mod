package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

final class LegacyReportScreen extends ForgeUiHost {
    LegacyReportScreen(GuiScreen parent){
        super(parent,ErrorReportClient.view(()->Minecraft.getMinecraft().displayGuiScreen(parent)),Theme.DEFAULT,1);
    }
}
