package com.saymuc.spotifymod.ui.components;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
public final class Surface extends UiNode {
    public enum Kind { BACKGROUND, PANEL, ELEVATED }
    private final Kind kind;
    private final int padding;
    public Surface(Kind kind,int padding){if(kind==null||padding<0)throw new IllegalArgumentException();this.kind=kind;this.padding=padding;}
    @Override protected void layoutChildren(){for(UiNode child:children())if(child.visible())child.layout(bounds().inset(padding));}
    @Override protected void draw(UiRenderBackend b,Theme t){
        if(kind==Kind.BACKGROUND)b.rect(bounds(),t.background);
        else if(b.nativeControls())b.rect(bounds(),0xcc202a31);
        else b.roundedRect(bounds(),t.radius,kind==Kind.PANEL?t.surface:t.elevated);
    }
}
