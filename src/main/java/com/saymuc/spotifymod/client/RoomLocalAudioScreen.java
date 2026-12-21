package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.nio.file.Files;

/** A guest explicitly supplies an authorized recording locally, identified by the room track ID. */
final class RoomLocalAudioScreen extends Screen {
    private final Screen parent;
    private String message="";
    RoomLocalAudioScreen(Screen parent){super(Component.literal("Áudio local"));this.parent=parent;}
    @Override protected void init(){
        int x=width/2-85,y=height/2+31;
        addRenderableWidget(Button.builder(Component.literal("Copiar caminho WAV"),b->{
            var room=PartyClient.get().room();
            if(room==null||room.current()==null){message="Nenhuma faixa na sala.";return;}
            try{
                var path=PartyClient.get().audioPath(room.current().track().uri());Files.createDirectories(path.getParent());
                minecraft.keyboardHandler.setClipboard(path.toAbsolutePath().toString());message="Caminho copiado. Salve seu WAV nele.";
            }catch(Exception ex){message="Não foi possível preparar o caminho.";}
        }).bounds(x,y,170,20).build());
        addRenderableWidget(Button.builder(Component.literal("Voltar"),b->onClose()).bounds(x,y+24,170,20).build());
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void render(GuiGraphics g,int mx,int my,float delta){
        g.fill(0,0,width,height,0xE8182329);int y=height/2-65;
        g.drawCenteredString(font,title,width/2,y,0xFFF3F5F6);
        g.drawCenteredString(font,font.plainSubstrByWidth("Use uma gravação que você tem autorização para ouvir.",width-12),width/2,y+19,0xFFA7B8BF);
        g.drawCenteredString(font,font.plainSubstrByWidth("WAV PCM 16-bit · 44,1/48 kHz · mono/stereo · até 64 MiB",width-12),width/2,y+31,0xFFA7B8BF);
        var room=PartyClient.get().room();
        if(room!=null&&room.current()!=null)g.drawCenteredString(font,font.plainSubstrByWidth(room.current().track().title(),width-20),width/2,y+44,0xFF65D6A4);
        g.drawCenteredString(font,PartyClient.get().localAudioLabel(),width/2,y+56,0xFFF3F5F6);
        if(!message.isBlank())g.drawCenteredString(font,message,width/2,y+70,0xFFA7B8BF);
        super.render(g,mx,my,delta);
    }
}
