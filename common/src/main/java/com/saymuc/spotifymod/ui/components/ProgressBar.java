package com.saymuc.spotifymod.ui.components;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
public final class ProgressBar extends UiNode {
    private double progress;
    public void setProgress(double v){progress=Double.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
    @Override protected void draw(UiRenderBackend b,Theme t){
        Rect r=bounds();int h=Math.min(r.height,6);
        Rect rail=new Rect(r.x,r.y+(r.height-h)/2,r.width,h);
        b.roundedRect(rail,3,t.border);
        int filled=(int)Math.round(rail.width*progress);
        if(filled>0)b.roundedRect(new Rect(rail.x,rail.y,filled,h),3,t.accent);
    }
}
