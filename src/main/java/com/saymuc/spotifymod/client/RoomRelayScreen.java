package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Explicit opt-in: the user chooses the trusted relay and its access key. */
final class RoomRelayScreen extends Screen {
    private final Screen parent;
    private EditBox url,key;
    private String error="";
    private int x,y,w;
    RoomRelayScreen(Screen parent){super(Component.literal("Relay de salas"));this.parent=parent;}
    @Override protected void init(){
        w=Math.min(350,width-20);x=(width-w)/2;y=Math.max(12,(height-165)/2);
        url=new EditBox(font,x,y+42,w,20,Component.literal("Endereço do relay"));
        url.setMaxLength(250);url.setValue(PartyClient.get().relayUrl());url.setHint(Component.literal("https://relay.exemplo.com"));addRenderableWidget(url);
        key=new EditBox(font,x,y+80,w,20,Component.literal("Chave de acesso do relay"));
        key.setMaxLength(256);key.setHint(Component.literal("Chave (em branco mantém a atual)"));addRenderableWidget(key);
        addRenderableWidget(Button.builder(Component.literal("Salvar"),b->save(url.getValue(),key.getValue())).bounds(x,y+111,(w-4)/2,20).build());
        addRenderableWidget(Button.builder(Component.literal("Desativar relay"),b->save("","")).bounds(x+(w+4)/2,y+111,(w-4)/2,20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancelar"),b->onClose()).bounds(x,y+135,w,20).build());
    }
    private void save(String endpoint,String access){
        try{
            PartyClient.get().configureRelay(endpoint,access);
            minecraft.setScreen(new MusicRoomsScreen(parent));if(PartyClient.get().available())PartyClient.get().refresh();
        }catch(Exception e){error=e instanceof IllegalArgumentException?e.getMessage():"Não foi possível salvar a configuração.";}
    }
    @Override public void onClose(){minecraft.setScreen(new MusicRoomsScreen(parent));}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void render(GuiGraphics g,int mx,int my,float delta){
        g.fill(0,0,width,height,0xE8182329);
        g.drawCenteredString(font,title,width/2,y,0xFFF3F5F6);
        g.drawString(font,font.plainSubstrByWidth("Use um relay de confiança. Envia nome e comandos da sala.",w),x,y+15,0xFFA7B8BF,false);
        g.drawString(font,"Endereço HTTPS (HTTP apenas localhost)",x,y+31,0xFFA7B8BF,false);
        g.drawString(font,"Chave de acesso (não é a senha do Spotify)",x,y+69,0xFFA7B8BF,false);
        if(!error.isBlank())g.drawString(font,font.plainSubstrByWidth(error,w),x,y+102,0xFFFF8B80,false);
        super.render(g,mx,my,delta);
    }
}
