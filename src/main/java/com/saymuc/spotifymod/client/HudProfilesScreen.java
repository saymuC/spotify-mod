package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

/** Profile CRUD and explicit clipboard import/export. Never reads arbitrary files or account data. */
final class HudProfilesScreen extends Screen {
    private final Screen parent;
    private final PreferencesStore store=SpotifyModClient.preferences();
    private EditBox name,emoji;
    private String status="";
    private boolean error;
    HudProfilesScreen(Screen parent){super(Component.literal("Perfis do miniplayer"));this.parent=parent;}

    @Override protected void init() {
        int w=Math.min(330,width-18),x=(width-w)/2,y=Math.max(34,(height-170)/2);
        int small=42, half=(w-4)/2;
        var active=store.get().profile();
        addRenderableWidget(Button.builder(Component.literal("‹"),b->cycle(-1)).bounds(x,y,small,20).build());
        addRenderableWidget(Button.builder(Component.literal("›"),b->cycle(1)).bounds(x+w-small,y,small,20).build());
        name=new EditBox(font,x,y+34,w-70,20,Component.literal("Nome do perfil"));
        name.setMaxLength(80);name.setValue(active.name());
        emoji=new EditBox(font,x+w-64,y+34,64,20,Component.literal("Emoji"));
        emoji.setMaxLength(16);emoji.setValue(active.emoji());
        name.setResponder(v->rename());emoji.setResponder(v->rename());
        addRenderableWidget(name);addRenderableWidget(emoji);
        addRenderableWidget(Button.builder(Component.literal("Novo perfil"),b->create()).bounds(x,y+60,half,20).build());
        addRenderableWidget(Button.builder(Component.literal("Excluir perfil"),b->confirmDelete()).bounds(x+half+4,y+60,w-half-4,20).build());
        addRenderableWidget(Button.builder(Component.literal("Copiar JSON"),b->exportProfile()).bounds(x,y+86,half,20).build());
        addRenderableWidget(Button.builder(Component.literal("Colar JSON"),b->importProfile()).bounds(x+half+4,y+86,w-half-4,20).build());
        addRenderableWidget(Button.builder(Component.literal("Voltar ao editor"),b->onClose()).bounds(x,y+112,w,20).build());
    }
    private void rename() {
        if(name==null||emoji==null)return;
        String n=name.getValue(),e=emoji.getValue();
        store.update(p->p.withProfile(p.profile().rename(n,e)));
    }
    private void cycle(int delta) {
        var p=store.get().hudProfiles();int i=p.profiles().indexOf(p.active());
        var next=p.profiles().get(Math.floorMod(i+delta,p.profiles().size()));
        store.update(v->v.withProfiles(v.hudProfiles().select(next.id())));status="";rebuildWidgets();
    }
    private void create() {
        try {
            store.update(p->p.withProfiles(p.hudProfiles().add(p.profile().rename("Perfil "+(p.hudProfiles().profiles().size()+1),"♪"))));
            notice("Perfil criado e salvo.",false);rebuildWidgets();
        }catch(RuntimeException ex){notice(ex.getMessage(),true);}
    }
    private void confirmDelete() {
        var active=store.get().profile();
        minecraft.setScreen(new ConfirmScreen(confirmed->{
            if(confirmed){store.update(p->p.withProfiles(p.hudProfiles().delete(active.id())));notice("Perfil excluído.",false);}
            minecraft.setScreen(this);
        },Component.literal("Excluir "+active.name()+"?"),Component.literal("Esta ação é permanente. O perfil será excluído para sempre.")));
    }
    private void exportProfile() {
        minecraft.keyboardHandler.setClipboard(HudProfileJson.exportProfile(store.get().profile()));
        notice("JSON copiado. Compartilhe com quem quiser.",false);
    }
    private void importProfile() {
        try {
            var profile=HudProfileJson.importProfile(minecraft.keyboardHandler.getClipboard());
            store.update(p->p.withProfiles(p.hudProfiles().add(profile)));
            notice("Perfil importado e salvo.",false);rebuildWidgets();
        }catch(RuntimeException ex){notice(ex.getMessage()==null?"JSON inválido.":ex.getMessage(),true);}
    }
    private void notice(String message,boolean failed){status=message;error=failed;}
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void render(GuiGraphics g,int mx,int my,float tick) {
        g.fill(0,0,width,height,0xF0151A20);
        g.drawCenteredString(font,title,width/2,8,0xFFF5F7F8);
        var p=store.get().hudProfiles();var active=p.active();
        int w=Math.min(330,width-18),x=(width-w)/2,y=Math.max(34,(height-170)/2);
        g.drawCenteredString(font,font.plainSubstrByWidth(active.emoji()+" "+active.name()+" ("+(p.profiles().indexOf(active)+1)+"/"+p.profiles().size()+")",w-92),width/2,y+6,0xFF65D6A4);
        g.drawString(font,"Nome",x,y+24,0xFFBCC8CC,false);
        g.drawString(font,"Emoji",x+w-64,y+24,0xFFBCC8CC,false);
        super.render(g,mx,my,tick);
        if(!status.isEmpty())g.drawCenteredString(font,font.plainSubstrByWidth(status,width-12),width/2,y+138,error?0xFFFF8787:0xFF65D6A4);
        g.drawCenteredString(font,"JSON inclui apenas a aparência, nunca a conta.",width/2,height-12,0xFFBCC8CC);
    }
}
