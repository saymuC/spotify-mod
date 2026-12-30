package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

final class LegacyReportScreen extends ForgeUiHost {
    LegacyReportScreen(GuiScreen parent){
        super(parent,ErrorReportClient.view(()->Minecraft.getMinecraft().displayGuiScreen(parent),s->Theme.playerMenu()==Theme.CLASSIC_MENU?Minecraft.getMinecraft().fontRendererObj.getStringWidth(s.replace('§','?')):com.saymuc.spotifymod.ui.typography.SharedFont.width(s,Theme.DEFAULT.body)),Theme.playerMenu(),1);
    }
}
