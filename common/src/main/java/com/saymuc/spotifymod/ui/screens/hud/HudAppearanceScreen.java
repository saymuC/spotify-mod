package com.saymuc.spotifymod.ui.screens.hud;

import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import static com.saymuc.spotifymod.ui.screens.hud.HudAppearanceView.*;
import java.util.*;

public final class HudAppearanceScreen extends UiNode {
    private final Actions actions;
    private State state;
    private final Label heading=new Label("HUD Studio · aparência",Label.Role.HEADING);
    private final Label feedback=new Label("",Label.Role.MUTED);
    private final UiNode preview;
    private final Button close;
    private ScrollColumn form;
    private TextField name,emoji;
    private Button palette,scale;
    private final Map<Format,Button> presets=new EnumMap<>(Format.class);
    private String confirmId;
    public HudAppearanceScreen(Actions actions){
        this.actions=Objects.requireNonNull(actions);state=actions.state();
        preview=new UiNode(){@Override protected void draw(UiRenderBackend b,Theme t){b.roundedRect(bounds(),Theme.RADIUS,t.surface);actions.preview(b,bounds().inset(4));}};
        close=button("Voltar",()->invoke(Action.CLOSE,"","",0));add(heading);add(preview);add(feedback);add(close);build();
    }
    private Button button(String label,Runnable callback){return new Button(label,Button.Kind.SECONDARY,callback);}
    private Label label(String value){return new Label(value,Label.Role.MUTED);}
    private static Flex row(UiNode... nodes){Flex f=new Flex(true,0,4);for(UiNode n:nodes)f.add(n);return f;}
    private void build(){
        if(form!=null)remove(form);form=new ScrollColumn();presets.clear();add(form);
        if(confirmId!=null){
            form.append(label("Excluir este perfil permanentemente?"),24);
            form.append(new Button("Confirmar exclusão",Button.Kind.DANGER,()->{String id=confirmId;confirmId=null;invoke(Action.DELETE,id,"",0);}),28);
            form.append(button("Cancelar",()->{confirmId=null;build();}),28);return;
        }
        form.append(label("Formatos"),18);
        Flex formats=new Flex(true,0,3);
        for(Format f:Format.values()){
            Button b=button(f==Format.COMPACT?"Compacto":f==Format.WIDE?"Faixa":f==Format.CARD?"Cartão":f==Format.SIMPLE?"Simples":"Custom",()->invoke(Action.PRESET,f.name(),"",0));
            presets.put(f,b);formats.add(b);
        }
        form.append(formats,28);
        scale=button("",()->invoke(Action.SCALE,"","",.1));
        form.append(row(button("-",()->invoke(Action.SCALE,"","",-.1)),scale,button("+",()->invoke(Action.SCALE,"","",.1))),28);
        palette=button("",()->invoke(Action.PALETTE,"","",0));form.append(palette,28);
        form.append(row(button("Editar elementos",()->invoke(Action.EDIT,"","",0)),button("Posicionar HUD",()->invoke(Action.POSITION,"","",0))),28);
        form.append(label("Perfis · "+state.profiles.size()),18);
        for(Profile p:state.profiles){
            Button b=button(p.emoji+" "+p.name,()->invoke(Action.SELECT,p.id,"",0));b.setSelected(p.id.equals(state.selected));form.append(b,28);
        }
        name=new TextField(40,false,c->true,v->{});name.setValue(state.name);
        emoji=new TextField(8,false,c->true,v->{});emoji.setValue(state.emoji);name.setWeight(3);
        form.append(label("Nome e símbolo"),18);form.append(row(name,emoji),28);
        form.append(row(button("Renomear",()->invoke(Action.RENAME,name.value(),emoji.value(),0)),button("Novo perfil",()->invoke(Action.CREATE,"","",0))),28);
        form.append(row(button("Copiar JSON",()->invoke(Action.COPY,"","",0)),button("Colar JSON",()->invoke(Action.PASTE,"","",0))),28);
        form.append(new Button("Excluir perfil",Button.Kind.DANGER,()->{confirmId=state.selected;build();}),28);
        sync();
    }
    private void sync(){for(Map.Entry<Format,Button> e:presets.entrySet())e.getValue().setSelected(e.getKey()==state.format);
        if(palette!=null)palette.setLabel("Cor: "+state.palette);if(scale!=null)scale.setLabel(Math.round(state.scale*100)+"%");}
    private void invoke(Action action,String value,String extra,double number){
        String result=actions.perform(action,value,extra,number);feedback.setText(result.isEmpty()?"":result);state=actions.state();
        switch(action){case SELECT:case CREATE:case DELETE:case PASTE:case RENAME:build();break;default:sync();}
    }
    public void refresh(){State next=actions.state();if(!next.selected.equals(state.selected)||!next.name.equals(state.name)||!next.emoji.equals(state.emoji)||next.profiles.size()!=state.profiles.size()){state=next;build();}else{state=next;sync();}}
    @Override protected void layoutChildren(){
        Rect r=bounds().inset(6);int head=Math.min(25,r.height),foot=Math.min(28,r.height/4);heading.layout(new Rect(r.x,r.y,r.width,head));
        close.layout(new Rect(r.x,r.bottom()-foot,r.width,foot));
        feedback.layout(new Rect(r.x,r.bottom()-foot-16,r.width,16));
        int h=Math.max(0,r.height-head-foot-20),y=r.y+head;
        if(r.width>=480){int w=r.width/2;preview.layout(new Rect(r.x,y,w-5,h));form.layout(new Rect(r.x+w,y,r.width-w,h));}
        else{int p=Math.min(100,h/2);preview.layout(new Rect(r.x,y,r.width,p));form.layout(new Rect(r.x,y+p+4,r.width,Math.max(0,h-p-4)));}
    }
    @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
}
