package com.saymuc.spotifymod.ui.components;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
public final class ProgressBar extends UiNode {
    private double progress;
    public void setProgress(double v){progress=Double.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
    @Override protected void draw(UiRenderBackend b,Theme t){
        Rect r=bounds();int h=Math.min(r.height,b.nativeControls()?4:6);
        Rect rail=new Rect(r.x,r.y+(r.height-h)/2,r.width,h);
        if(b.nativeControls())b.rect(rail,0xff455259);else b.roundedRect(rail,3,t.border);
        int filled=(int)Math.round(rail.width*progress);
        if(filled>0){Rect value=new Rect(rail.x,rail.y,filled,h);if(b.nativeControls())b.rect(value,t.accent);else b.roundedRect(value,3,t.accent);}
    }
}
