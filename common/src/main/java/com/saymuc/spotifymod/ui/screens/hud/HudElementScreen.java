package com.saymuc.spotifymod.ui.screens.hud;

import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.*;
import com.saymuc.spotifymod.ui.theme.Theme;
import static com.saymuc.spotifymod.ui.screens.hud.HudElementView.*;
import java.util.*;

/** Element editor: the same controls and preview on both clients. */
public final class HudElementScreen extends UiNode {
    private final Actions actions;
    private State state;
    private String selected="";
    private final Label heading=new Label("HUD Studio · elementos",Label.Role.HEADING),status=new Label("",Label.Role.MUTED).fit();
    private final UiNode preview;
    private final Button back;
    private ScrollColumn form;
    private TextField fg,bg;
    private RgbPicker picker;
    private boolean backgroundRgb;
    private Button rgbForeground,rgbBackground;
    private Button visibility,alignment,shortcut;
    private Label textScale;
    private final List<Label> metrics=new ArrayList<>();
    public HudElementScreen(Actions actions){
        this.actions=Objects.requireNonNull(actions);state=actions.state();
        preview=new UiNode(){
            private boolean dragging;
            private Rect area(){return bounds().inset(4);}
            @Override public boolean focusable(){return true;}
            @Override protected void draw(UiRenderBackend b,Theme t){b.roundedRect(bounds(),Theme.RADIUS,t.surface);actions.preview(b,area(),selected);}
            @Override public void pointerDown(double x,double y){
                String hit=actions.begin(area(),x,y);dragging=hit!=null;
                if(hit!=null&&!hit.equals(selected)){selected=hit;build();}
            }
            @Override public void pointerMove(double x,double y){if(dragging)actions.drag(x,y);}
            @Override public void pointerRelease(double x,double y,boolean inside){if(dragging){dragging=false;actions.end(x,y);refresh(true);}}
            @Override public void pointerCancel(){if(dragging){dragging=false;actions.cancel();}}
        };
        back=button("Voltar",()->invoke(Action.CLOSE,"",0));add(heading);add(preview);add(status);build();
    }
    private Button button(String s,Runnable r){return new Button(s,Button.Kind.SECONDARY,r);}
    private Label label(String s){return new Label(s,Label.Role.BODY).fit();}
    private static Flex row(UiNode... nodes){Flex f=new Flex(true,0,4);for(UiNode n:nodes)f.add(n);return f;}
    private Element element(){for(Element e:state.elements)if(e.id.equals(selected))return e;return null;}
    private void select(int direction){
        int index=-1;for(int i=0;i<state.elements.size();i++)if(state.elements.get(i).id.equals(selected))index=i;
        int next=Math.floorMod(index+1+direction,state.elements.size()+1)-1;
        selected=next<0?"":state.elements.get(next).id;build();
    }
    private void build(){
        if(form!=null)remove(form);remove(back);form=new ScrollColumn();add(form);add(back);metrics.clear();visibility=alignment=shortcut=null;textScale=null;fg=bg=null;
        Element e=element();
        if(e==null&&!selected.isEmpty())selected="";
        Label target=new Label(e==null?"Painel":e.name,Label.Role.HEADING).fit();target.setWeight(4);
        form.append(row(button("<",()->select(-1)),target,button(">",()->select(1))),30);
        form.append(label("Arraste para mover; use o canto para redimensionar."),18);
        if(e!=null){
            visibility=button("",()->invoke(Action.VISIBILITY,"",0));form.append(visibility,28);
            step("X",Action.MOVE_X,.02);step("Y",Action.MOVE_Y,.02);step("Largura",Action.WIDTH,.02);step("Altura",Action.HEIGHT,.02);
            if(e.text){
                alignment=button("",()->invoke(Action.ALIGN,"",0));form.append(alignment,28);
                textScale=label("");textScale.setWeight(3);
                form.append(row(button("-",()->invoke(Action.TEXT_SIZE,"",-.1)),textScale,button("+",()->invoke(Action.TEXT_SIZE,"",.1))),28);
            }
            if(e.shortcut){shortcut=button("",()->invoke(Action.SHORTCUT,"",0));form.append(shortcut,28);}
        }else{
            step("Posição X",Action.POSITION_X,.05);step("Posição Y",Action.POSITION_Y,.05);
            if(state.custom){step("Largura do painel",Action.CANVAS_WIDTH,8);step("Altura do painel",Action.CANVAS_HEIGHT,8);}
        }
        fg=new TextField(7,false,c->c=='#'||Character.digit(c,16)>=0,v->{});fg.setPlaceholder("#RRGGBB");
        bg=new TextField(7,false,c->c=='#'||Character.digit(c,16)>=0,v->{});bg.setPlaceholder("#RRGGBB");
        fg.onSubmit(()->invoke(Action.FOREGROUND,fg.value(),0));bg.onSubmit(()->invoke(Action.BACKGROUND,bg.value(),0));
        form.append(label("Cor e fundo HEX"),20);
        form.append(row(fg,button("Aplicar",()->invoke(Action.FOREGROUND,fg.value(),0)),button("Padrão",()->invoke(Action.CLEAR_FOREGROUND,"",0))),28);
        form.append(row(bg,button("Aplicar",()->invoke(Action.BACKGROUND,bg.value(),0)),button("Padrão",()->invoke(Action.CLEAR_BACKGROUND,"",0))),28);
        form.append(button("Fundo transparente",()->invoke(Action.TRANSPARENT,"",0)),28);
        rgbForeground=button("RGB cor",()->{backgroundRgb=false;syncPicker();});
        rgbBackground=button("RGB fundo",()->{backgroundRgb=true;syncPicker();});
        form.append(row(rgbForeground,rgbBackground),28);
        picker=new RgbPicker(color->invoke(backgroundRgb?Action.BACKGROUND:Action.FOREGROUND,RgbPicker.hex(color),0));
        form.append(picker,96);
        form.append(button("Editor clássico / RGB avançado",()->invoke(Action.CLASSIC,"",0)),28);
        refresh(true);
    }
    private void step(String name,Action action,double delta){
        Label value=label(name);value.setWeight(3);metrics.add(value);
        form.append(row(button("-",()->invoke(action,"",-delta)),value,button("+",()->invoke(action,"",delta))),28);
    }
    private void invoke(Action action,String value,double amount){
        String result=actions.perform(selected,action,value,amount);status.setText(result);refresh(result.isEmpty());
    }
    public void reload(){state=actions.state();build();}
    private void refresh(boolean fields){
        state=actions.state();Element e=element();
        if(e!=null){
            visibility.setLabel(e.visible?"Visível: Sim":"Visível: Não");
            if(alignment!=null)alignment.setLabel("Alinhar: "+e.alignment);
            if(textScale!=null)textScale.setText("Texto "+pct(e.textScale));
            if(shortcut!=null)shortcut.setLabel("Rótulo da tecla: "+(e.shortcutShown?"Sim":"Não"));
            metrics.get(0).setText("X: "+pct(e.x));metrics.get(1).setText("Y: "+pct(e.y));
            metrics.get(2).setText("Largura: "+pct(e.w));metrics.get(3).setText("Altura: "+pct(e.h));
        }else{
            metrics.get(0).setText("Posição X: "+pct(state.positionX));metrics.get(1).setText("Posição Y: "+pct(state.positionY));
            if(state.custom&&metrics.size()>=4){metrics.get(2).setText("Largura: "+state.canvasWidth);metrics.get(3).setText("Altura: "+state.canvasHeight);}
        }
        if(fields&&fg!=null){
            Element colors=e==null?state.panel:e;
            fg.setValue(colors==null?"":colors.foreground);bg.setValue(colors==null||colors.transparent?"":colors.background);
            syncPicker();
        }
    }
    private void syncPicker(){
        if(picker==null)return;
        Element e=element();if(e==null)e=state.panel;
        String hex=e==null?"":backgroundRgb?e.background:e.foreground;
        try{picker.setColor(Integer.parseInt(hex.replace("#",""),16));}catch(NumberFormatException ignored){picker.setColor(0xffffff);}
        rgbForeground.setSelected(!backgroundRgb);rgbBackground.setSelected(backgroundRgb);
    }
    private static String pct(double n){return Math.round(n*100)+"%";}
    @Override protected void layoutChildren(){
        Rect r=bounds().inset(6);int head=Math.min(25,r.height),foot=Math.min(28,r.height/4);heading.layout(new Rect(r.x,r.y,r.width,head));
        back.layout(new Rect(r.x,r.bottom()-foot,r.width,foot));status.layout(new Rect(r.x,r.bottom()-foot-16,r.width,16));
        int h=Math.max(0,r.height-head-foot-20),y=r.y+head;
        if(r.width>=480){int w=r.width/2;preview.layout(new Rect(r.x,y,w-5,h));form.layout(new Rect(r.x+w,y,r.width-w,h));}
        else{int p=Math.min(92,h/3);preview.layout(new Rect(r.x,y,r.width,p));form.layout(new Rect(r.x,y+p+4,r.width,Math.max(0,h-p-4)));}
    }
    @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
}
