package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

final class LegacyUpdatesScreen extends ForgeUiHost {
    private final UpdateClient.View view;
    LegacyUpdatesScreen(GuiScreen parent){this(parent,UpdateClient.view(()->Minecraft.getMinecraft().displayGuiScreen(parent),uri->{try{java.awt.Desktop.getDesktop().browse(uri);}catch(Exception e){throw new IllegalStateException(e);}}));}
    private LegacyUpdatesScreen(GuiScreen parent,UpdateClient.View view){super(parent,view,Theme.playerMenu(),1);this.view=view;}
    @Override public void updateScreen(){view.refresh();}
}
