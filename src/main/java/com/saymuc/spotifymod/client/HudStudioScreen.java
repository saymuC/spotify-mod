package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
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
    private final Button[] elementButtons=new Button[Element.values().length];
    private EditBox foreground,background;
    private HudColorPopup popup;
    private Button transparent;
    double[] popupSquare(){return popup==null?null:popup.square();}
    private boolean refreshing;
    private int inspectorY,fieldX,fieldW;
    private HudProfile draft;
    private Element selected;
    private HudProfile.Box dragStart;
    private double startX,startY;
    private boolean resize;
    private HudProfile.Canvas parentStart;
    private PanelLayout.Placement parentPreview;
    private boolean movingParent;
    private boolean dirty;
    private long lastSave;
    private Button paletteButton,shortcutToggle,textMinus,textPlus,alignmentButton;
    private int side,canvasX,canvasY,canvasW,canvasH;

    HudStudioScreen(Screen parent) { super(Component.literal("Editor do miniplayer")); this.parent=parent; }
    @Override protected void init() {
        flush();popup=null;
        draft=store.get().profile();
        side=Math.min(132,Math.max(92,width/4));
        canvasX=side+12;canvasY=37;canvasW=Math.max(1,width-canvasX-8);canvasH=Math.max(1,height-170);
        inspectorY=canvasY+canvasH+15;
        int row=Math.min(17,Math.max(9,(height-66)/Element.values().length));
        for(var e:Element.values()) {
            checkboxes[e.ordinal()]=addRenderableWidget(Button.builder(Component.empty(), b->toggle(e))
                    .bounds(7,37+e.ordinal()*row,20,row-1).build());
            checkboxes[e.ordinal()].setTooltip(Tooltip.create(Component.literal("Mostrar / esconder "+e.label)));
            elementButtons[e.ordinal()]=addRenderableWidget(Button.builder(Component.literal(e.label), b->select(e))
                    .bounds(29,37+e.ordinal()*row,side-35,row-1).build());
        }
        int w=Math.max(42,(width-26)/4);
        paletteButton=addRenderableWidget(Button.builder(Component.empty(),b->{
            flush(); draft=draft.withPalette(draft.palette().next()); changed(true); refresh();
        }).bounds(7,17,w,18).build());
        addRenderableWidget(Button.builder(Component.literal("Perfis"),b->{
            flush();minecraft.setScreen(new HudProfilesScreen(this));
        }).bounds(11+w,17,w,18).build());
        addRenderableWidget(Button.builder(Component.literal("Painel"),b->select(null)).bounds(15+2*w,17,w,18).build());
        addRenderableWidget(Button.builder(Component.literal("Restaurar"),b->{
            draft=draft.resetLayout(); selected=null; changed(true);refresh();
        }).bounds(19+3*w,17,w,18).build());
        addRenderableWidget(Button.builder(Component.literal("Concluir"),b->onClose()).bounds(width-86,height-23,79,18).build());
        fieldX=canvasX+Math.min(55,Math.max(25,canvasW-128));fieldW=Math.max(34,Math.min(68,width-fieldX-91));
        foreground=colorField(inspectorY,false);
        background=colorField(inspectorY+21,true);
        transparent=addRenderableWidget(Button.builder(Component.empty(),b->{
            popup=null;draft=draft.withColor(selected,true,0);changed(true);refreshColors();
        }).bounds(canvasX+Math.max(0,canvasW-85),inspectorY+42,Math.min(85,canvasW),18).build());
        shortcutToggle=addRenderableWidget(Button.builder(Component.empty(),b->{
            if(selected==null)store.update(p->p.withShortcutLabels(!p.shortcutLabelsEnabled()));
            else if(selected.hasShortcut()){draft=draft.withShortcutLabel(selected,!draft.shortcutLabel(selected));changed(true);}
            refresh();
        }).bounds(canvasX,inspectorY+42,Math.max(1,Math.min(145,canvasW-89)),18).build());
        textMinus=addRenderableWidget(Button.builder(Component.literal("− Texto"),b->changeText(-.1))
                .bounds(canvasX,inspectorY+63,Math.min(68,canvasW/2),15).build());
        textPlus=addRenderableWidget(Button.builder(Component.literal("+ Texto"),b->changeText(.1))
                .bounds(canvasX+Math.min(72,canvasW/2),inspectorY+63,Math.min(68,canvasW/2),15).build());
        alignmentButton=addRenderableWidget(Button.builder(Component.empty(),b->{
            if(selected==null||!selected.hasText())return;
            var box=PanelLayout.template(draft).box(selected);
            draft=draft.withBox(selected,box.withAlignment(box.alignment().next()));changed(true);refresh();
        }).bounds(canvasX,inspectorY+81,Math.max(1,Math.min(140,canvasW)),17).build());
        if(draft.format()==PlayerPreferences.Format.CUSTOM){
            EditBox name=new EditBox(font,width/2-65,1,130,15,Component.literal("Nome do formato"));
            name.setMaxLength(40);name.setValue(draft.name());
            name.setResponder(v->{draft=draft.rename(v,draft.emoji());changed(true);});
            addRenderableWidget(name);
        }
        refresh();
    }
    private void changeText(double delta){
        draft=PanelLayout.resizeText(draft,selected,delta);changed(true);refresh();
    }
    private EditBox colorField(int y,boolean bg) {
        EditBox field=new EditBox(font,fieldX,y,fieldW,18,Component.literal(bg?"Fundo HEX":"Cor HEX"));
        field.setMaxLength(7);
        field.setResponder(value->{
            if(refreshing)return;
            Integer color=HudProfile.Colors.parse(value);
            if(color!=null){draft=draft.withColor(selected,bg,color);changed(true);}
        });
        addRenderableWidget(field);
        int resetX=fieldX+fieldW+3;
        addRenderableWidget(Button.builder(Component.literal("Padrão"),b->{
            draft=draft.withColor(selected,bg,null);changed(true);refreshColors();
        }).bounds(resetX,y,47,18).build());
        int[] quick={0xFFFFFF,0x1DB954,0xFF784C,0xA88CFF,0x161A20};
        int swatchX=resetX+50;
        if(swatchX+35<=width-3){
            final int anchor=swatchX;
            addRenderableWidget(Button.builder(Component.literal("RGB"),b->openPopup(bg,anchor,y))
                    .bounds(swatchX,y,35,18).build());
            swatchX+=38;
        } else field.setTooltip(Tooltip.create(Component.literal("Clique com botão direito para abrir a paleta")));
        for(int i=0;i<quick.length&&swatchX+14<=width-8;i++,swatchX+=16) {
            int color=quick[i];
            var b=addRenderableWidget(Button.builder(Component.literal("■").withStyle(style->style.withColor(color)), ignored->{
                draft=draft.withColor(selected,bg,color);changed(true);refreshColors();
            }).bounds(swatchX,y,14,18).build());
            b.setTooltip(Tooltip.create(Component.literal(HudProfile.Colors.hex(color))));
        }
        return field;
    }
    private void openPopup(boolean bg,int anchor,int y){
        Element target=selected;
        popup=new HudColorPopup(width,anchor,y,Math.max(28,Math.min(112,(y-canvasY-20)/2)),color(bg),rgb->{
            draft=draft.withColor(target,bg,rgb);changed(false);refreshColors();
        });
        dragStart=null;parentStart=null;parentPreview=null;setFocused(null);
    }
    private int fallback(boolean bg) {
        var c=draft.palette();
        if(selected==null)return bg?c.background:c.accent;
        if(bg)return switch(selected){case TITLE,ARTIST,LYRICS,INDICATOR->c.background;default->c.surface;};
        return switch(selected){case COVER,ARTIST,LYRICS->c.muted;case PROGRESS->c.accent;
            case INDICATOR->PlayingIndicator.GREEN;default->c.text;};
    }
    private int color(boolean bg){return draft.colors().resolve(selected,bg,fallback(bg));}
    private void refreshColors() {
        refreshing=true;
        foreground.setValue(HudProfile.Colors.hex(color(false)));
        background.setValue(color(true)==0?"":HudProfile.Colors.hex(color(true)));
        if(transparent!=null)transparent.setMessage(Component.literal(color(true)==0?"✓ Sem fundo":"Sem fundo"));
        refreshing=false;
    }
    private void select(Element e) {
        popup=null;selected=e;dragStart=null;setFocused(null);refresh();
    }
    private void refresh() {
        var t=PanelLayout.template(draft);
        paletteButton.setMessage(Component.literal("Cor: "+draft.palette().label));
        for(var e:Element.values()) {
            checkboxes[e.ordinal()].setMessage(Component.literal(t.visible(e)?"[x]":"[ ]"));
            elementButtons[e.ordinal()].setMessage(Component.literal(font.plainSubstrByWidth(e.label,side-39))
                    .withStyle(selected==e?net.minecraft.ChatFormatting.YELLOW:net.minecraft.ChatFormatting.WHITE));
            elementButtons[e.ordinal()].setTooltip(Tooltip.create(Component.literal(e.label)));
        }
        shortcutToggle.visible=selected==null||selected.hasShortcut();
        shortcutToggle.active=shortcutToggle.visible;
        boolean enabled=selected==null?store.get().shortcutLabelsEnabled():draft.shortcutLabel(selected);
        shortcutToggle.setMessage(Component.literal((selected==null?"Rótulos globais: ":"Rótulo da tecla: ")+(enabled?"Sim":"Não")));
        shortcutToggle.setTooltip(Tooltip.create(Component.literal(selected==null?"Oculta ou mostra todos os rótulos":"Apenas este botão; a preferência global tem prioridade.")));
        boolean text=selected!=null&&selected.hasText();
        textMinus.visible=textPlus.visible=alignmentButton.visible=text;
        alignmentButton.active=text;
        if(text)alignmentButton.setMessage(Component.literal("Alinhar: "+t.box(selected).alignment().label));
        textMinus.active=text&&t.box(selected).textScale()>HudProfile.Box.MIN_TEXT_SCALE+.001;
        textPlus.active=text&&t.box(selected).textScale()<HudProfile.Box.MAX_TEXT_SCALE-.001;
        if(text){
            String label="Tamanho do texto: "+Math.round(t.box(selected).textScale()*100)+"%";
            textMinus.setTooltip(Tooltip.create(Component.literal(label)));textPlus.setTooltip(Tooltip.create(Component.literal(label)));
        }
        refreshColors();
    }
    private void toggle(Element e) {
        popup=null;var b=PanelLayout.template(draft).box(e);
        draft=draft.withBox(e,b.visible()?b.shown(false):PanelLayout.showBox(draft,e));selected=e;changed(true);refresh();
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
    @Override public void removed(){flush();dragStart=null;parentStart=null;parentPreview=null;super.removed();}
    @Override public void onClose(){flush();minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}

    PanelLayout.Placement preview() {
        var t=PanelLayout.template(draft);
        int liveH=popup==null?canvasH:Math.max(15,Math.min(canvasH,popup.top()-canvasY-4));
        double scale=Math.max(.01,Math.min(2.0,Math.min((canvasW-10.0)/t.width(),(liveH-10.0)/t.height())));
        if(draft.format()==PlayerPreferences.Format.CUSTOM){
            var p=PanelLayout.place(t,Math.max(.01,scale*.82),store.get().hudPosition(),canvasW,liveH);
            return new PanelLayout.Placement(t,canvasX+p.x(),canvasY+p.y(),p.scale(),p.travelX(),p.travelY(),canvasX+p.marginX(),canvasY+p.marginY());
        }
        double x=canvasX+(canvasW-t.width()*scale)/2,y=canvasY+(liveH-t.height()*scale)/2;
        return new PanelLayout.Placement(t,x,y,scale,0,0,0,0);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partialTick) {
        g.fill(0,0,width,height,0xF0151A20);
        if(draft.format()!=PlayerPreferences.Format.CUSTOM)g.drawCenteredString(font,title,width/2,5,0xFFF5F7F8);
        g.fill(5,36,side,Math.max(37,height-29),0xFF252F36);
        g.fill(canvasX,canvasY,canvasX+canvasW,canvasY+canvasH,0xFF10161B);
        for(int x=canvasX+8;x<canvasX+canvasW;x+=16)
            for(int y=canvasY+8;y<canvasY+canvasH;y+=16)g.fill(x,y,x+1,y+1,0xFF324148);
        super.render(g,mx,my,partialTick);
        var place=preview(); var prefs=store.get();
        if(!prefs.profile().equals(draft))prefs=prefs.withProfile(draft);
        panel.draw(g,place,SpotifyModClient.spotify(),prefs,false,true,-1,-1);
        if(draft.format()==PlayerPreferences.Format.CUSTOM){
            int x=(int)place.x(),y=(int)place.y(),r=(int)(place.x()+place.template().width()*place.scale()),b=(int)(place.y()+place.template().height()*place.scale());
            g.fill(x,y,r,y+1,0xFF65D6A4);g.fill(x,b-1,r,b,0xFF65D6A4);
            g.fill(x,y,x+1,b,0xFF65D6A4);g.fill(r-1,y,r,b,0xFF65D6A4);
            g.fill(r-5,b-5,r,b,0xFF65D6A4);
            g.drawString(font,draft.canvas().width()+" × "+draft.canvas().height(),x+2,y+2,0xFF65D6A4,false);
        }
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
        String name=draft.emoji()+" "+draft.name()+" · "+(selected==null?"Painel":selected.label);
        g.drawCenteredString(font,font.plainSubstrByWidth(name,canvasW-4),messageX,inspectorY-11,0xFFF5F7F8);
        g.drawString(font,font.plainSubstrByWidth(selected==null?"Destaque":"Texto",fieldX-canvasX-12),canvasX,inspectorY+5,0xFFD3DEE4,false);
        g.drawString(font,"Fundo",canvasX,inspectorY+26,0xFFD3DEE4,false);
        if(fieldX-canvasX>45){g.fill(fieldX-9,inspectorY+3,fieldX-2,inspectorY+15,color(false));g.fill(fieldX-9,inspectorY+24,fieldX-2,inspectorY+36,color(true));}
        if(selected==null&&draft.format()==PlayerPreferences.Format.SIMPLE&&draft.colors().override(null,true)==null)
            g.drawString(font,"Transparente",canvasX,inspectorY-23,0xFF65D6A4,false);
        if(popup!=null)popup.draw(g);
        g.drawString(font,dirty?"Salvando...":"Salvamento automático",7,height-17,0xFF65D6A4,false);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick) {
        if(popup!=null){
            if(e.button()==0&&popup.click(e.x(),e.y()))return true;
            popup=null;flush();
        }
        if(e.button()==1&&e.x()>=fieldX&&e.x()<fieldX+fieldW&&e.y()>=inspectorY&&e.y()<inspectorY+39){
            boolean bg=e.y()>=inspectorY+21;openPopup(bg,fieldX+fieldW,inspectorY+(bg?21:0));return true;
        }
        if(super.mouseClicked(e,doubleClick))return true;
        if(e.button()!=0)return false;
        var p=preview();if(!p.contains(e.x(),e.y()))return false;
        double x=p.localX(e.x()),y=p.localY(e.y());
        if(draft.format()==PlayerPreferences.Format.CUSTOM&&(y<PanelLayout.HEADER||x>=p.template().width()-7&&y>=p.template().height()-7)){
            parentStart=draft.canvas();parentPreview=p;movingParent=y<PanelLayout.HEADER;startX=e.x();startY=e.y();selected=null;refresh();return true;
        }
        // Selected element's handle wins if another element overlaps it.
        Element hit=null;
        if(selected!=null&&p.template().visible(selected)) {
            var b=p.template().rect(selected);
            if(b.contains(x,y)&&x>=b.x()+b.w()-6&&y>=b.y()+b.h()-6)hit=selected;
        }
        if(hit==null)hit=p.template().elementAt(x,y);
        select(hit);
        if(hit==null)return true;
        var b=p.template().rect(hit);dragStart=p.template().box(hit);
        resize=x>=b.x()+b.w()-6&&y>=b.y()+b.h()-6;
        startX=e.x();startY=e.y();return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy) {
        if(e.button()==0&&popup!=null&&popup.drag(e.x(),e.y()))return true;
        if(e.button()==0&&parentStart!=null&&parentPreview!=null){
            double x=e.x()-startX,y=e.y()-startY;
            if(movingParent){
                var pos=parentPreview.positionAt(parentPreview.x()+x,parentPreview.y()+y,store.get().hudPosition());
                store.update(p->p.withPosition(true,pos));
            }else {draft=draft.withCanvas(parentStart.width()+(int)Math.round(x/parentPreview.scale()),parentStart.height()+(int)Math.round(y/parentPreview.scale()));changed(false);}
            return true;
        }
        if(e.button()!=0||dragStart==null||selected==null)return super.mouseDragged(e,dx,dy);
        var p=preview();double x=(e.x()-startX)/(p.template().width()*p.scale()),
                y=(e.y()-startY)/((p.template().height()-PanelLayout.HEADER)*p.scale());
        var box=resize?dragStart.resize(dragStart.w()+x,dragStart.h()+y):dragStart.move(dragStart.x()+x,dragStart.y()+y);
        draft=draft.withBox(selected,box);changed(false);return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if(e.button()==0&&popup!=null&&popup.release()){flush();return true;}
        if(e.button()==0&&parentStart!=null){parentStart=null;parentPreview=null;flush();return true;}
        if(e.button()==0&&dragStart!=null){
            dragStart=null;
            if(selected!=null&&draft.format()==PlayerPreferences.Format.CUSTOM){
                var box=PanelLayout.template(draft).box(selected);
                draft=draft.withBox(selected,PanelLayout.fitBox(draft,selected,box));changed(false);
            }
            flush();return true;
        }
        return super.mouseReleased(e);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if(popup!=null&&e.key()==GLFW.GLFW_KEY_ESCAPE){popup=null;flush();return true;}
        if(!(getFocused() instanceof EditBox)&&selected!=null&&PanelLayout.template(draft).visible(selected)) {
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
