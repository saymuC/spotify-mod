package com.saymuc.spotifymod.client;
import net.minecraft.client.gui.GuiScreen;

/** The global overlay handles all dragging/resizing and the pencil. */
final class LegacyPositionScreen extends LegacyScreen {
    LegacyPositionScreen(GuiScreen parent){super(parent);}
    void build(){button("Editar elementos",width/2-100,height-45,100,()->mc.displayGuiScreen(new LegacyHudScreen(this)));button("Voltar",width/2+3,height-45,97,this::back);}
    void drawContent(int x,int y,float d){heading("Arraste o painel, as bordas ou clique no lápis");}
}
