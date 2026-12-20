package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import static com.saymuc.spotifymod.client.HudProfile.Element;

/** Live appearance editor. All geometry uses the same renderer and normalized model as gameplay. */
final class HudStudioScreen extends Screen {
    private final Screen parent;
    private final PreferencesStore store=SpotifyModClient.preferences();
    private final MiniPlayerPanel panel=new MiniPlayerPanel();
    private final Button[] checkboxes=new Button[Element.values().length];
    private HudProfile draft;
    private Element selected;
    private HudProfile.Box dragStart;
    private double startX,startY;
    private boolean resize;
    private boolean dirty;
    private long lastSave;
    private Button paletteButton;
    private int side,canvasX,canvasY,canvasW,canvasH;

    HudStudioScreen(Screen parent) { super(Component.literal("Editor do miniplayer")); this.parent=parent; }
    @Override protected void init() {
        flush();
        draft=store.get().profile();
        side=Math.min(116,Math.max(92,width/4));
        canvasX=side+12;canvasY=37;canvasW=Math.max(1,width-canvasX-8);canvasH=Math.max(1,height-94);
        int row=Math.min(17,Math.max(12,(height-70)/Element.values().length));
        for(var e:Element.values()) {
            checkboxes[e.ordinal()]=addRenderableWidget(Button.builder(Component.empty(), b->toggle(e))
                    .bounds(7,37+e.ordinal()*row,side-13,row-1).build());
        }
        int w=Math.max(42,(width-26)/4);
        paletteButton=addRenderableWidget(Button.builder(Component.empty(),b->{
            flush(); draft=draft.withPalette(draft.palette().next()); changed(true); refresh();
        }).bounds(7,17,w,18).build());
        addRenderableWidget(Button.builder(Component.literal("Perfis / JSON"),b->{
            flush();minecraft.setScreen(new HudProfilesScreen(this));
        }).bounds(11+w,17,w,18).build());
        addRenderableWidget(Button.builder(Component.literal("Cores RGB"),b->{
            flush();minecraft.setScreen(new HudColorsScreen(this,selected));
        }).bounds(15+2*w,17,w,18).build());
        addRenderableWidget(Button.builder(Component.literal("Restaurar"),b->{
            draft=draft.resetLayout(); selected=null; changed(true);refresh();
        }).bounds(19+3*w,17,w,18).build());
        addRenderableWidget(Button.builder(Component.literal("Concluir"),b->onClose()).bounds(width-86,height-23,79,18).build());
        refresh();
    }
    private void refresh() {
        var t=PanelLayout.template(draft);
        paletteButton.setMessage(Component.literal("Cor: "+draft.palette().label));
        for(var e:Element.values()) {
            String name=(t.visible(e)?"[x] ":"[ ] ")+e.label;
            checkboxes[e.ordinal()].setMessage(Component.literal(name));
        }
    }
    private void toggle(Element e) {
        var b=PanelLayout.template(draft).box(e);
        draft=draft.withBox(e,b.shown(!b.visible()));selected=b.visible()?null:e;changed(true);refresh();
    }
    private void changed(boolean force) {
        dirty=true;
        if(force||System.nanoTime()-lastSave>=150_000_000L)flush();
    }
    private void flush() {
        if(!dirty||draft==null)return;
        HudProfile snapshot=draft;
        store.update(p->p.withProfile(snapshot)); dirty=false;lastSave=System.nanoTime();
    }
    @Override public void tick(){if(dirty&&System.nanoTime()-lastSave>=150_000_000L)flush();}
    @Override public void removed(){flush();dragStart=null;super.removed();}
    @Override public void onClose(){flush();minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}

    PanelLayout.Placement preview() {
        var t=PanelLayout.template(draft);
        double scale=Math.max(.01,Math.min(2.0,Math.min((canvasW-10.0)/t.width(),(canvasH-10.0)/t.height())));
        double x=canvasX+(canvasW-t.width()*scale)/2,y=canvasY+(canvasH-t.height()*scale)/2;
        return new PanelLayout.Placement(t,x,y,scale,0,0,0,0);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partialTick) {
        g.fill(0,0,width,height,0xF0151A20);
        g.drawCenteredString(font,title,width/2,5,0xFFF5F7F8);
        g.fill(5,36,side,Math.max(37,height-29),0xFF252F36);
        g.fill(canvasX,canvasY,canvasX+canvasW,canvasY+canvasH,0xFF10161B);
        for(int x=canvasX+8;x<canvasX+canvasW;x+=16)
            for(int y=canvasY+8;y<canvasY+canvasH;y+=16)g.fill(x,y,x+1,y+1,0xFF324148);
        super.render(g,mx,my,partialTick);
        var place=preview(); var prefs=store.get().withProfile(draft);
        panel.draw(g,place,SpotifyModClient.spotify(),prefs,false,true,-1,-1);
        if(selected!=null&&place.template().visible(selected)) {
            var b=place.template().rect(selected);
            int x=(int)Math.floor(place.x()+b.x()*place.scale()),y=(int)Math.floor(place.y()+b.y()*place.scale());
            int r=(int)Math.ceil(place.x()+(b.x()+b.w())*place.scale()),bottom=(int)Math.ceil(place.y()+(b.y()+b.h())*place.scale());
            int color=0xFFF6DB7C;
            g.fill(x,y,r,y+1,color);g.fill(x,bottom-1,r,bottom,color);
            g.fill(x,y,x+1,bottom,color);g.fill(r-1,y,r,bottom,color);
            g.fill(Math.max(x,r-5),Math.max(y,bottom-5),r,bottom,color);
        }
        int messageX=canvasX+canvasW/2;
        String name=draft.emoji()+" "+draft.name()+" · "+(selected==null?"Selecione um elemento":selected.label);
        g.drawCenteredString(font,font.plainSubstrByWidth(name,canvasW-4),messageX,height-47,0xFFF5F7F8);
        g.drawCenteredString(font,font.plainSubstrByWidth("Arraste • canto amarelo redimensiona",canvasW-4),messageX,height-35,0xFFB7C5CB);
        g.drawString(font,dirty?"Salvando...":"Salvamento automático",7,height-17,0xFF65D6A4,false);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick) {
        if(super.mouseClicked(e,doubleClick))return true;
        if(e.button()!=0)return false;
        var p=preview();if(!p.contains(e.x(),e.y()))return false;
        double x=p.localX(e.x()),y=p.localY(e.y());
        // Selected element's handle wins if another element overlaps it.
        Element hit=null;
        if(selected!=null&&p.template().visible(selected)) {
            var b=p.template().rect(selected);
            if(b.contains(x,y)&&x>=b.x()+b.w()-6&&y>=b.y()+b.h()-6)hit=selected;
        }
        if(hit==null)hit=p.template().elementAt(x,y);
        selected=hit;
        if(hit==null)return true;
        var b=p.template().rect(hit);dragStart=p.template().box(hit);
        resize=x>=b.x()+b.w()-6&&y>=b.y()+b.h()-6;
        startX=e.x();startY=e.y();return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if(e.button()!=0||dragStart==null||selected==null)return super.mouseDragged(e,dx,dy);
        var p=preview();double x=(e.x()-startX)/(p.template().width()*p.scale()),
                y=(e.y()-startY)/((p.template().height()-PanelLayout.HEADER)*p.scale());
        var box=resize?dragStart.resize(dragStart.w()+x,dragStart.h()+y):dragStart.move(dragStart.x()+x,dragStart.y()+y);
        draft=draft.withBox(selected,box);changed(false);return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if(e.button()==0&&dragStart!=null){dragStart=null;flush();return true;}
        return super.mouseReleased(e);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if(selected!=null&&PanelLayout.template(draft).visible(selected)) {
            double dx=e.key()==GLFW.GLFW_KEY_LEFT?-.01:e.key()==GLFW.GLFW_KEY_RIGHT?.01:0;
            double dy=e.key()==GLFW.GLFW_KEY_UP?-.01:e.key()==GLFW.GLFW_KEY_DOWN?.01:0;
            if(dx!=0||dy!=0) {
                var b=PanelLayout.template(draft).box(selected);
                draft=draft.withBox(selected,b.move(b.x()+dx,b.y()+dy));changed(true);return true;
            }
        }
        return super.keyPressed(e);
    }
}
