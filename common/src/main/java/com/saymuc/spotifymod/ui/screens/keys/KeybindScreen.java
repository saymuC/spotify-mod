package com.saymuc.spotifymod.ui.screens.keys;

import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.*;

public final class KeybindScreen extends UiNode {
    public static final class Binding {
        public final String id,name,key;
        public final boolean conflict;
        public Binding(String id,String name,String key,boolean conflict){this.id=id;this.name=name;this.key=key;this.conflict=conflict;}
    }
    public static String displayKey(String label){return "↵".equals(label)?"Enter":label;}
    public interface Actions {
        List<Binding> bindings();
        void reset(String id);
        void resetAll();
        void close();
    }
    private final Actions actions;
    private final ScrollColumn rows=new ScrollColumn();
    private final Label title=new Label("Atalhos / teclas",Label.Role.HEADING),hint=new Label("",Label.Role.MUTED).fit();
    private final Map<String,Button> buttons=new LinkedHashMap<>();
    private final Map<String,Label> labels=new LinkedHashMap<>();
    private final Button resetAll,back;
    private String selected;
    public KeybindScreen(Actions actions){
        this.actions=Objects.requireNonNull(actions);
        add(title);add(hint);add(rows);
        for(Binding item:actions.bindings()){
            Label label=new Label("",Label.Role.BODY).fit();label.setWeight(3);labels.put(item.id,label);
            Button b=new Button(item.key,Button.Kind.SECONDARY,()->{selected=item.id;refresh();});
            buttons.put(item.id,b);
            Button reset=new Button("Restaurar",Button.Kind.SECONDARY,()->{actions.reset(item.id);refresh();});
            Flex row=new Flex(true,0,4);row.add(label);row.add(b);row.add(reset);rows.append(row,30);
        }
        resetAll=new Button("Restaurar padrões",Button.Kind.SECONDARY,()->{selected=null;actions.resetAll();refresh();});
        back=new Button("Voltar",Button.Kind.PRIMARY,actions::close);add(resetAll);add(back);refresh();
    }
    public String selected(){return selected;}
    /** Called after the platform has persisted the captured native key. */
    public void assigned(){selected=null;refresh();}
    public void refresh(){
        hint.setText(selected==null?"Conflito = mesmo atalho em outro controle.":"Pressione tecla ou mouse. Esc limpa o atalho.");
        for(Binding binding:actions.bindings()){
            Button b=buttons.get(binding.id);if(b==null)continue;
            b.setLabel(binding.id.equals(selected)?"...":binding.key);
            b.setSelected(binding.id.equals(selected));
            labels.get(binding.id).setText(binding.name+(binding.conflict?" · Conflito":""));
        }
    }
    @Override protected void layoutChildren(){
        Rect r=bounds().inset(6);int w=Math.min(540,r.width),x=r.x+(r.width-w)/2;
        title.layout(new Rect(x,r.y,w,24));hint.layout(new Rect(x,r.y+25,w,20));
        rows.layout(new Rect(x,r.y+47,w,Math.max(0,r.height-79)));
        int half=(w-4)/2;resetAll.layout(new Rect(x,r.bottom()-28,Math.max(0,half),28));
        back.layout(new Rect(x+Math.max(0,half)+4,r.bottom()-28,Math.max(0,w-half-4),28));
    }
    @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
}
