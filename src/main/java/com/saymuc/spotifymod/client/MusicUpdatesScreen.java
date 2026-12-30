package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

final class MusicUpdatesScreen extends FabricUiHost {
    private final UpdateClient.View view;
    MusicUpdatesScreen(Screen parent){this(parent,UpdateClient.view(()->Minecraft.getInstance().setScreen(parent),uri->net.minecraft.util.Util.getPlatform().openUri(uri)));}
    private MusicUpdatesScreen(Screen parent,UpdateClient.View view){super(parent,view,Theme.playerMenu(),1);this.view=view;}
    @Override public void tick(){view.refresh();}
}
