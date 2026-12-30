package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.screens.hud.HudAppearanceView;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.*;
import com.saymuc.spotifymod.ui.typography.SharedFont;
import java.util.*;
import java.util.function.*;

/** Existing HudProfile/HudRenderer, projected into a shared workbench without changing its schema. */
final class HudAppearanceBinding implements HudAppearanceView.Actions {
    private final PreferencesStore store;
    private final Consumer<HudAppearanceView.Action> navigate;
    private final Supplier<String> getClipboard;
    private final Consumer<String> setClipboard;
    private final Function<String,String> keyLabels;
    private final HudRenderer renderer=new HudRenderer();
    HudAppearanceBinding(PreferencesStore store,Consumer<HudAppearanceView.Action> navigate,Supplier<String> getClipboard,Consumer<String> setClipboard,Function<String,String> keyLabels){
        this.store=store;this.navigate=navigate;this.getClipboard=getClipboard;this.setClipboard=setClipboard;this.keyLabels=keyLabels;
    }
    public HudAppearanceView.State state(){
        var p=store.get().profile();var state=new HudAppearanceView.State();state.selected=p.id();state.name=p.name();state.emoji=p.emoji();
        state.format=HudAppearanceView.Format.valueOf(p.format().name());state.scale=p.scale();state.palette=p.palette().label;
        state.profiles=store.get().hudProfiles().profiles().stream().map(v->new HudAppearanceView.Profile(v.id(),v.name(),v.emoji())).toList();return state;
    }
    public String perform(HudAppearanceView.Action action,String value,String extra,double number){
        try{
            switch(action){
                case SELECT -> store.update(p->p.withProfiles(p.hudProfiles().select(value)));
                case PRESET -> store.update(p->p.withProfile(p.profile().withFormat(PlayerPreferences.Format.valueOf(value),p.profile().scale())));
                case SCALE -> store.update(p->p.withProfile(p.profile().withScale(p.profile().scale()+number)));
                case PALETTE -> store.update(p->p.withProfile(p.profile().withPalette(p.profile().palette().next())));
                case RENAME -> store.update(p->p.withProfile(p.profile().rename(value,extra)));
                case CREATE -> store.update(p->p.withProfiles(p.hudProfiles().add(p.profile().rename("Perfil "+(p.hudProfiles().profiles().size()+1),"♪"))));
                case DELETE -> store.update(p->p.withProfiles(p.hudProfiles().delete(value)));
                case COPY -> {setClipboard.accept(HudProfileJson.exportProfile(store.get().profile()));return "JSON copiado.";}
                case PASTE -> {var profile=HudProfileJson.importProfile(getClipboard.get());store.update(p->p.withProfiles(p.hudProfiles().add(profile)));return "Perfil importado.";}
                default -> navigate.accept(action);
            }
            return "";
        }catch(RuntimeException e){return e.getMessage()==null?"Não foi possível alterar a aparência.":e.getMessage();}
    }
    public void preview(UiRenderBackend b,Rect area){
        preview(b,area,store.get(),new PlayerPreferences.Position(.5,.5));
    }
    void preview(UiRenderBackend b,Rect area,PlayerPreferences p,PlayerPreferences.Position position){
        if(area.empty())return;
        var sample=PlaybackState.EMPTY.withTrack("","Música de exemplo","Artista de exemplo","",180000,"").withPosition(42000).withPlaying(true).withVolume(35);
        var place=PanelLayout.place(p.profile(),position,area.width,area.height);
        b.pushTransform();
        try{
            b.translate(area.x,area.y);
            renderer.draw(new Canvas(b),place,new HudRenderer.View(sample,Lyrics.NONE,42000,true),p,false,true,false,-1,-1);
        }finally{b.popTransform();}
    }
    private final class Canvas implements HudCanvas {
        private final UiRenderBackend b;
        Canvas(UiRenderBackend b){this.b=b;}
        private TextStyle style(int color){return new TextStyle(9,color,false);}
        public void push(){b.pushTransform();}public void pop(){b.popTransform();}
        public void translate(float x,float y){b.translate(x,y);}public void scale(float scale){b.scale(scale);}
        public void fill(int x,int y,int right,int bottom,int color){if(right>x&&bottom>y)b.rect(new Rect(x,y,right-x,bottom-y),color);}
        public void text(String text,int x,int y,int color){b.text(text,x,y,style(color));}
        public void centered(String text,int x,int y,int color){text(text,x-width(text)/2,y,color);}
        public int width(String text){return b.textWidth(text,style(0xffffffff));}
        public int lineHeight(){return b.lineHeight(style(0xffffffff));}
        public Object fontIdentity(){return SharedFont.class;}
        public boolean cover(String uri,int x,int y,int size){return false;}
        public String keyLabel(String action){return keyLabels.apply(action);}
    }
}
