package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import java.io.IOException;

/** Edits the same validated profile/JSON model as modern Fabric. */
final class LegacyHudScreen extends LegacyScreen {
    private final PreferencesStore store=ForgeSpotifyMod.prefs();
    private final HudRenderer renderer=new HudRenderer();
    private HudProfile.Element selected;
    private boolean background=false,popup,dragging,resizing;
    private double startX,startY;
    private HudProfile.Box initial;
    private double hue;
    private int elementPage;
    private final ForgeColorPalette palette=new ForgeColorPalette();
    LegacyHudScreen(GuiScreen parent){super(parent);}
    HudProfile profile(){return store.get().profile();}
    private void edit(java.util.function.UnaryOperator<HudProfile> fn){store.update(p->p.withProfile(fn.apply(p.profile())));}
    void build(){
        int y=26,side=Math.min(105,width/3);
        var elements=HudProfile.Element.values();
        int pageSize=Math.max(2,Math.min(9,(height-85)/22));
        int pages=(elements.length+pageSize-1)/pageSize;elementPage=Math.min(elementPage,pages-1);
        for(int i=elementPage*pageSize;i<Math.min(elements.length,(elementPage+1)*pageSize);i++){
            var e=elements[i];
            button(PanelLayout.template(profile()).visible(e)?"[x]":"[ ]",3,y,22,()->{
                selected=e;background=false;popup=false;edit(p->p.withBox(e,PanelLayout.template(p).visible(e)?PanelLayout.template(p).box(e).shown(false):PanelLayout.showBox(p,e)));refresh();});
            button(e.label,27,y,Math.max(1,side-29),()->{selected=e;background=false;popup=false;refresh();});
            y+=22;
        }
        button((elementPage+1)+"/"+pages+" >",3,y,side-5,()->{elementPage=(elementPage+1)%pages;refresh();});
        if(selected!=null&&selected.hasShortcut())
            button("Tecla: "+profile().shortcutLabel(selected),3,y+22,side-5,()->{edit(p->p.withShortcutLabel(selected,!p.shortcutLabel(selected)));refresh();});
        int bottom=height-37,cx=side+4,available=width-cx-4,step=Math.max(24,available/5);
        button("Formato",cx,bottom,step-2,()->{edit(p->p.withFormat(PlayerPreferences.Format.values()[(p.format().ordinal()+1)%PlayerPreferences.Format.values().length],p.scale()));refresh();});
        button("Perfis",cx+step,bottom,step-2,()->mc.displayGuiScreen(new Profiles(this)));
        button(background?"Fundo":"Texto",cx+2*step,bottom,step-2,()->{background=!background;refresh();});
        button("RGB",cx+3*step,bottom,step-2,()->{popup=!popup;int c=profile().colors().resolve(selected,background,profile().palette().accent);hue=ColorPickerModel.hsv(c)[0];});
        button("Voltar",cx+4*step,bottom,step-2,this::back);
        button("Fundo transparente",cx, height-60,Math.min(105,available/2),()->edit(p->p.withColor(selected,true,0)));
        button("Restaurar cor",cx+Math.min(108,available/2+2),height-60,Math.min(87,available/2-2),()->edit(p->p.withColor(selected,background,null)));
        if(selected!=null&&selected.hasText()){
            var minus=button("- Texto",cx,height-82,Math.min(75,available/2),()->{edit(p->PanelLayout.resizeText(p,selected,-.1));refresh();});
            var plus=button("+ Texto",cx+Math.min(79,available/2+2),height-82,Math.min(75,available/2-2),()->{edit(p->PanelLayout.resizeText(p,selected,.1));refresh();});
            var box=PanelLayout.template(profile()).box(selected);
            button("Alinhar: "+box.alignment().label,cx,height-104,Math.max(1,Math.min(140,available)),()->{edit(p->p.withBox(selected,PanelLayout.template(p).box(selected).withAlignment(PanelLayout.template(p).box(selected).alignment().next())));refresh();});
            var scale=box.textScale();
            minus.enabled=scale>HudProfile.Box.MIN_TEXT_SCALE+.001;plus.enabled=scale<HudProfile.Box.MAX_TEXT_SCALE-.001;
        }
        if(profile().format()==PlayerPreferences.Format.CUSTOM){
            button("Largura +",cx,25,68,()->edit(p->p.withCanvas(p.canvas().width()+12,p.canvas().height())));
            button("Largura -",cx+70,25,68,()->edit(p->p.withCanvas(p.canvas().width()-12,p.canvas().height())));
            button("Altura +",cx,47,68,()->edit(p->p.withCanvas(p.canvas().width(),p.canvas().height()+8)));
            button("Altura -",cx+70,47,68,()->edit(p->p.withCanvas(p.canvas().width(),p.canvas().height()-8)));
        }
    }
    private PanelLayout.Placement placement(){
        var t=PanelLayout.template(profile());int side=Math.min(105,width/3);
        double scale=Math.max(.2,Math.min(1.3,Math.min((width-side-12)/(double)t.width(),(height-180)/(double)t.height())));
        // Center within the editor workspace (not changing the saved gameplay anchor).
        return new PanelLayout.Placement(t,side+(width-side-t.width()*scale)/2.0,Math.max(64,(height-104-t.height()*scale)/2),scale,0,0,0,0);
    }
    @Override void drawContent(int mx,int my,float delta){
        heading(selected==null?"Editor HUD — painel":("Editor HUD — "+selected.label));
        var p=placement();
        drawRect((int)p.x()-1,(int)p.y()-1,(int)(p.x()+p.template().width()*p.scale())+1,(int)(p.y()+p.template().height()*p.scale())+1,0xFF54726A);
        drawRect((int)p.x(),(int)p.y(),(int)(p.x()+p.template().width()*p.scale()),(int)(p.y()+p.template().height()*p.scale()),0xFF15191D);
        renderer.draw(ForgeCanvas.INSTANCE,p,ForgeSpotifyMod.view(),store.get(),true,true,false,mx,my);
        if(selected!=null&&p.template().visible(selected)){
            var r=p.template().rect(selected);
            int x=(int)(p.x()+r.x()*p.scale()),y=(int)(p.y()+r.y()*p.scale()),right=(int)(x+r.w()*p.scale()),bottom=(int)(y+r.h()*p.scale());
            drawRect(x,y,right,y+1,0xFFFFFFFF);drawRect(x,bottom-1,right,bottom,0xFFFFFFFF);
            drawRect(x,y,x+1,bottom,0xFFFFFFFF);drawRect(right-1,y,right,bottom,0xFFFFFFFF);drawRect(right-4,bottom-4,right,bottom,0xFFFFFFFF);
        }
    }
    private int popupX(){return Math.max(4,width-210);}
    private int popupY(){return Math.max(22,height-157);}
    @Override public void drawScreen(int mx,int my,float delta){
        super.drawScreen(mx,my,delta);
        if(!popup)return;
        palette.draw(popupX(),popupY(),hue);
    }
    @Override public void onGuiClosed(){palette.close();super.onGuiClosed();}

    private boolean choose(int mx,int my){
        if(!popup)return false;int x=popupX(),y=popupY();
        if(mx>=x+108&&mx<x+200&&my>=y+4&&my<y+96){
            int color=ColorPickerModel.rgb(hue,(mx-x-108)/91.0,1-(my-y-4)/91.0);edit(p->p.withColor(selected,background,color));return true;
        }
        if(mx>=x&&mx<x+100&&my>=y&&my<y+100){
            for(var c:ForgeColorPalette.CELLS)if(ColorPickerModel.hit(mx-x-50-c.x(),my-y-50-c.y(),8)){
                hue=ColorPickerModel.hsv(c.color())[0];edit(p->p.withColor(selected,background,c.color()));break;
            }
            return true;
        }
        return false;
    }
    @Override protected void mouseClicked(int mx,int my,int b)throws IOException{
        if(b==0&&choose(mx,my))return;
        var p=placement();if(b==0&&p.contains(mx,my)){
            selected=p.template().elementAt(p.localX(mx),p.localY(my));background=false;popup=false;refresh();
            if(selected!=null){initial=p.template().box(selected);var r=p.template().rect(selected);startX=p.localX(mx);startY=p.localY(my);
                resizing=startX>=r.x()+r.w()-5&&startY>=r.y()+r.h()-5;dragging=true;
            }return;
        }
        super.mouseClicked(mx,my,b);
    }
    @Override protected void mouseClickMove(int mx,int my,int b,long time){
        if(b!=0||choose(mx,my)||!dragging||selected==null)return;
        var p=placement();double dx=(p.localX(mx)-startX)/p.template().width(),dy=(p.localY(my)-startY)/(p.template().height()-PanelLayout.HEADER);
        var next=resizing?initial.resize(initial.w()+dx,initial.h()+dy):initial.move(initial.x()+dx,initial.y()+dy);
        edit(v->v.withBox(selected,next));
    }
    @Override protected void mouseReleased(int x,int y,int b){if(b==0&&dragging&&selected!=null){edit(p->p.withBox(selected,PanelLayout.fitBox(p,selected,PanelLayout.template(p).box(selected))));dragging=false;}super.mouseReleased(x,y,b);}
    static final class Profiles extends LegacyScreen{
        final PreferencesStore store=ForgeSpotifyMod.prefs();GuiTextField name,emoji;boolean confirm;
        Profiles(GuiScreen parent){super(parent);}
        void build(){
            var list=store.get().hudProfiles();int x=width/2-110,y=24;
            name=field(list.active().name(),x,y,172,40);emoji=field(list.active().emoji(),x+176,y,44,8);
            button("< Perfil",x,y+24,106,()->cycle(-1));button("Perfil >",x+112,y+24,106,()->cycle(1));
            button("Renomear",x,y+48,106,()->{store.update(p->p.withProfile(p.profile().rename(name.getText(),emoji.getText())));refresh();});
            button("Novo formato",x+112,y+48,106,()->change(p->p.add(HudProfile.custom(name.getText()).rename(name.getText(),emoji.getText()))));
            button("Duplicar",x,y+72,106,()->change(p->p.add(p.active().rename(name.getText(),emoji.getText()))));
            button(confirm?"Confirmar exclusão":"Excluir",x+112,y+72,106,()->{if(confirm){confirm=false;change(p->p.delete(p.activeId()));}else{confirm=true;refresh();}});
            button("Exportar JSON",x,y+96,106,()->{setClipboardString(HudProfileJson.exportProfile(store.get().profile()));message="JSON copiado.";});
            button("Importar JSON",x+112,y+96,106,()->{try{var profile=HudProfileJson.importProfile(getClipboardString());change(p->p.add(profile));}catch(RuntimeException e){message="JSON inválido."; }});
            button("Voltar",x,y+120,218,this::back);
        }
        private void change(java.util.function.UnaryOperator<HudProfiles> fn){try{store.update(p->p.withProfiles(fn.apply(p.hudProfiles())));refresh();}catch(RuntimeException e){message=e.getMessage();}}
        private void cycle(int dir){confirm=false;change(p->{int n=p.profiles().size(),i=p.profiles().indexOf(p.active());return p.select(p.profiles().get((i+dir+n)%n).id());});}
        void drawContent(int mx,int my,float d){heading("Perfis — "+store.get().profile().emoji()+" "+store.get().profile().name());}
    }
}
