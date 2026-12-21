package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import java.util.List;

/** Preset shortcuts plus named, independently saved custom canvases. */
final class HudFormatsScreen extends Screen {
    private final Screen parent;
    private final PreferencesStore store=SpotifyModClient.preferences();
    private int index;
    private boolean initialized;
    private String status="";
    HudFormatsScreen(Screen parent){super(Component.literal("Formatos do miniplayer"));this.parent=parent;}
    private List<HudProfile> custom(){return store.get().hudProfiles().profiles().stream().filter(p->p.format()==PlayerPreferences.Format.CUSTOM).toList();}
    private HudProfile selected(){var list=custom();return list.isEmpty()?null:list.get(Math.floorMod(index,list.size()));}
    @Override protected void init(){
        if(!initialized){var list=custom();for(int i=0;i<list.size();i++)if(list.get(i).id().equals(store.get().profile().id()))index=i;initialized=true;}
        int w=Math.min(340,width-16),x=(width-w)/2,half=(w-4)/2,y=Math.max(28,(height-174)/2);
        String[] names={"Compacto","Faixa","Cartão","Simples"};
        var formats=PlayerPreferences.Format.values();
        for(int i=0;i<names.length;i++){var format=formats[i];
            addRenderableWidget(Button.builder(Component.literal(names[i]),b->preset(format)).bounds(x+(i%2)*(half+4),y+(i/2)*22,half,20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("‹"),b->{index--;rebuildWidgets();}).bounds(x,y+55,24,20).build());
        addRenderableWidget(Button.builder(Component.literal("›"),b->{index++;rebuildWidgets();}).bounds(x+w-24,y+55,24,20).build());
        var selected=selected();
        var use=addRenderableWidget(Button.builder(Component.literal("Usar"),b->use(false)).bounds(x,y+79,half,20).build());
        var edit=addRenderableWidget(Button.builder(Component.literal("Editar"),b->use(true)).bounds(x+half+4,y+79,half,20).build());
        use.active=edit.active=selected!=null;
        addRenderableWidget(Button.builder(Component.literal("Novo formato"),b->create()).bounds(x,y+101,half,20).build());
        var del=addRenderableWidget(Button.builder(Component.literal("Excluir"),b->delete()).bounds(x+half+4,y+101,half,20).build());del.active=selected!=null;
        var copy=addRenderableWidget(Button.builder(Component.literal("Copiar JSON"),b->{var a=selected();if(a!=null){minecraft.keyboardHandler.setClipboard(HudProfileJson.exportProfile(a));status="JSON copiado.";}}).bounds(x,y+123,half,20).build());copy.active=selected!=null;
        addRenderableWidget(Button.builder(Component.literal("Colar JSON"),b->importJson()).bounds(x+half+4,y+123,half,20).build());
        addRenderableWidget(Button.builder(Component.literal("Voltar"),b->onClose()).bounds(x,y+145,w,20).build());
    }
    private void preset(PlayerPreferences.Format f){
        try{
            store.update(p->{
                var profiles=p.hudProfiles();
                var base=profiles.active().format()!=PlayerPreferences.Format.CUSTOM?profiles.active():
                    profiles.profiles().stream().filter(v->v.format()!=PlayerPreferences.Format.CUSTOM).findFirst().orElse(null);
                if(base==null)profiles=profiles.add(HudProfile.defaults(f,p.profile().scale()));
                else profiles=profiles.select(base.id()).replace(base.withFormat(f,base.scale()));
                return p.withProfiles(profiles);
            });onClose();
        }catch(RuntimeException ex){status=ex.getMessage();}
    }
    private void use(boolean edit){
        var p=selected();if(p==null)return;
        store.update(v->v.withProfiles(v.hudProfiles().select(p.id())));
        if(edit)minecraft.setScreen(new HudStudioScreen(this));else onClose();
    }
    private void create(){
        try{
            int count=custom().size();
            if(count>=HudProfiles.MAX_PROFILES-1)throw new IllegalStateException("Limite de formatos personalizados.");
            store.update(p->p.withProfiles(p.hudProfiles().add(HudProfile.custom("Formato "+(count+1)))));
            index=custom().size()-1;
            minecraft.setScreen(new HudStudioScreen(this));
        }catch(RuntimeException ex){status=ex.getMessage();}
    }
    private void importJson(){
        try{
            if(custom().size()>=HudProfiles.MAX_PROFILES-1)throw new IllegalStateException("Limite de formatos personalizados.");
            var p=HudProfileJson.importProfile(minecraft.keyboardHandler.getClipboard());
            if(p.format()!=PlayerPreferences.Format.CUSTOM)throw new IllegalArgumentException("Use Perfis para importar um preset.");
            store.update(v->v.withProfiles(v.hudProfiles().add(p)));
            index=custom().size()-1;status="Formato importado.";rebuildWidgets();
        }catch(RuntimeException ex){status=ex.getMessage();}
    }
    private void delete(){
        var p=selected();if(p==null)return;
        minecraft.setScreen(new ConfirmScreen(ok->{
            if(ok){store.update(v->v.withProfiles(v.hudProfiles().delete(p.id())));status="Formato excluído.";}
            minecraft.setScreen(this);
        },Component.literal("Excluir "+p.name()+"?"),Component.literal("Esta ação não pode ser desfeita.")));
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        g.fill(0,0,width,height,0xF0151A20);g.drawCenteredString(font,title,width/2,8,0xFFFFFFFF);
        int y=Math.max(28,(height-174)/2);var p=selected();var list=custom();
        String label=p==null?"Nenhum formato personalizado":p.name()+" ("+(Math.floorMod(index,list.size())+1)+"/"+list.size()+")";
        g.drawCenteredString(font,font.plainSubstrByWidth(label,Math.min(280,width-80)),width/2,y+61,0xFF65D6A4);
        super.render(g,mx,my,dt);
        if(status!=null&&!status.isBlank())g.drawCenteredString(font,font.plainSubstrByWidth(status,width-10),width/2,height-11,0xFFFFD686);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}
}
