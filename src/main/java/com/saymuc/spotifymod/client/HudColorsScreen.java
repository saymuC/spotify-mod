package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Arbitrary RGB per component, with independent foreground and background overrides. */
final class HudColorsScreen extends Screen {
    private final Screen parent;
    private final PreferencesStore store=SpotifyModClient.preferences();
    private final MiniPlayerPanel panel=new MiniPlayerPanel();
    private int target;
    private EditBox foreground,background;
    private Button next;
    private int x,w;
    private boolean refreshing;
    HudColorsScreen(Screen parent,HudProfile.Element selected) {
        super(Component.literal("Cores do miniplayer"));this.parent=parent;
        target=selected==null?0:selected.ordinal()+1;
    }
    private HudProfile.Element element() {return target==0?null:HudProfile.Element.values()[target-1];}
    @Override protected void init() {
        w=Math.min(280,width-20);x=(width-w)/2;
        addRenderableWidget(Button.builder(Component.literal("<"),b->change(-1)).bounds(x,19,22,20).build());
        next=addRenderableWidget(Button.builder(Component.empty(),b->change(1)).bounds(x+26,19,w-52,20).build());
        addRenderableWidget(Button.builder(Component.literal(">"),b->change(1)).bounds(x+w-22,19,22,20).build());
        foreground=field(53,false);
        background=field(83,true);
        addRenderableWidget(Button.builder(Component.literal("Concluir"),b->onClose()).bounds(x,height-24,w,20).build());
        refresh();
    }
    private EditBox field(int y,boolean bg) {
        int fw=Math.min(86,w-112);
        EditBox box=new EditBox(font,x+63,y,fw,18,Component.literal(bg?"Fundo":"Cor"));
        box.setMaxLength(7);
        box.setResponder(value->{
            if(refreshing)return;
            Integer color=HudProfile.Colors.parse(value);
            if(color!=null)store.update(p->p.withProfile(p.profile().withColor(element(),bg,color)));
        });
        addRenderableWidget(box);
        addRenderableWidget(Button.builder(Component.literal("Padrão"),b->{
            store.update(p->p.withProfile(p.profile().withColor(element(),bg,null)));refresh();
        }).bounds(x+67+fw,y,51,18).build());
        return box;
    }
    private void change(int direction) {
        target=Math.floorMod(target+direction,HudProfile.Element.values().length+1);refresh();
    }
    private int fallback(HudProfile p, boolean bg) {
        var e=element();var c=p.palette();
        if(e==null)return bg?c.background:c.accent;
        if(bg)return switch(e){case TITLE,ARTIST,LYRICS->c.background;default->c.surface;};
        return switch(e){case COVER,ARTIST,LYRICS->c.muted;case PROGRESS->c.accent;default->c.text;};
    }
    private int color(boolean bg) {
        var p=store.get().profile();return p.colors().resolve(element(),bg,fallback(p,bg));
    }
    private void refresh() {
        refreshing=true;
        next.setMessage(Component.literal(element()==null?"Painel":element().label));
        foreground.setValue(HudProfile.Colors.hex(color(false)));background.setValue(HudProfile.Colors.hex(color(true)));
        refreshing=false;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        g.fill(0,0,width,height,0xF0151A20);
        g.drawCenteredString(font,title,width/2,6,0xFFFFFFFF);
        g.drawString(font,element()==null?"Destaque":"Cor / ícone",x,58,0xFFFFFFFF,false);
        g.drawString(font,"Fundo",x,88,0xFFFFFFFF,false);
        g.fill(x+w-16,54,x+w,70,color(false));g.fill(x+w-16,84,x+w,100,color(true));
        g.drawCenteredString(font,"Digite #RRGGBB · salva automaticamente",width/2,105,0xFFBBC8CC);
        int available=Math.max(1,height-141);
        var prefs=store.get();var t=PanelLayout.template(prefs.profile());
        double scale=Math.max(.01,Math.min(1.65,Math.min((width-16.0)/t.width(),(available-5.0)/t.height())));
        var p=new PanelLayout.Placement(t,(width-t.width()*scale)/2,117+(available-t.height()*scale)/2,scale,0,0,0,0);
        panel.draw(g,p,SpotifyModClient.spotify(),prefs,false,true,-1,-1);
        super.render(g,mx,my,delta);
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){minecraft.setScreen(parent);}
}
