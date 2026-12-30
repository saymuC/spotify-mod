package com.saymuc.spotifymod.ui.components;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.Objects;
import java.util.function.Consumer;

public final class Toggle extends UiNode {
    private final String label;
    private final Consumer<Boolean> changed;
    private boolean checked;
    public Toggle(String label,boolean checked,Consumer<Boolean> changed){
        this.label=Objects.requireNonNull(label);this.checked=checked;this.changed=Objects.requireNonNull(changed);
    }
    public boolean checked(){return checked;}
    public void setChecked(boolean value){checked=value;}
    @Override public boolean focusable(){return enabled();}
    @Override public void activate(){if(enabled()){checked=!checked;changed.accept(checked);}}
    @Override protected void draw(UiRenderBackend b,Theme t){
        if(b.nativeButton(bounds(),label+": "+(checked?"Sim":"Não"),enabled(),hovered()||focused()||pressed(),checked))return;
        Rect r=bounds().inset(4);
        if(focused())b.roundedRect(bounds(),t.radius,t.primary);
        b.roundedRect(bounds().inset(focused()?2:0),t.radius,t.surface);
        int size=Math.min(18,Math.min(r.height,r.width)),y=r.y+(r.height-size)/2;
        b.roundedRect(new Rect(r.x,y,size,size),4,checked?t.accent:t.border);
        if(checked)b.text("✓",r.x+2,y,t.onAccent);
        b.text(label,r.x+size+Theme.SM,r.y+Math.max(0,(r.height-b.lineHeight(t.body))/2),enabled()?t.body:t.muted);
    }
}
