package com.saymuc.spotifymod.ui.screens;
import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;

/** Deterministic offline catalogue preview. Not reachable from production screens. */
public final class ComponentPreview {
    public final TextField search=new TextField(40,false,c->true,v->{});
    public final TextField pin=new TextField(6,true,c->c>='0'&&c<='9',v->{});
    public final Button action;
    public final Toggle toggle=new Toggle("Permitir adicionar músicas",true,v->{});
    public final VirtualList list=new VirtualList(28,100,i->new Label("Sala "+(i+1)+" — anfitrião",Label.Role.BODY));
    public final UiNode root;
    public ComponentPreview(Runnable click){
        action=new Button("Criar sala",Button.Kind.PRIMARY,click);
        search.setValue("Música · João");pin.setValue("1234");
        Flex form=new Flex(false,8,4);
        form.add(new Label("Salas de música",Label.Role.HEADING));
        form.add(search);form.add(pin);form.add(toggle);form.add(action);
        ProgressBar progress=new ProgressBar();progress.setProgress(.42);form.add(progress);
        list.setWeight(3);form.add(list);
        Surface panel=new Surface(Surface.Kind.PANEL,8);panel.add(form);
        root=new UiNode(){
            @Override protected void layoutChildren(){
                Rect r=bounds();int w=Math.min(360,r.width),h=Math.min(232,r.height);
                panel.layout(new Rect(r.x+(r.width-w)/2,r.y+(r.height-h)/2,w,h));
            }
            @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
        };
        root.add(panel);
    }
}
