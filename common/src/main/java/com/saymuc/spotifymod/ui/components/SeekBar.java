package com.saymuc.spotifymod.ui.components;

import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.input.UiKey;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.function.DoubleConsumer;

/** Shares progress geometry and keyboard seeking; only explicit input invokes its action. */
public final class SeekBar extends UiNode {
    private final DoubleConsumer seek;
    private double progress,pressedValue;
    public SeekBar(DoubleConsumer seek){this.seek=seek;}
    public void setProgress(double value){progress=Double.isFinite(value)?Math.max(0,Math.min(1,value)):0;}
    @Override public boolean focusable(){return enabled();}
    @Override public void pointerDown(double x,double y){pressedValue=clamp((x-bounds().x)/Math.max(1,bounds().width));}
    @Override public void pointerActivate(){if(enabled())seek.accept(pressedValue);}
    @Override public boolean keyInput(int key,boolean shift,boolean control){
        if(!enabled())return false;
        double v=key==UiKey.LEFT?progress-.05:key==UiKey.RIGHT?progress+.05:key==UiKey.HOME?0:key==UiKey.END?1:Double.NaN;
        if(Double.isNaN(v))return false;seek.accept(clamp(v));return true;
    }
    private static double clamp(double value){return Math.max(0,Math.min(1,value));}
    @Override protected void draw(UiRenderBackend b,Theme t){
        Rect r=bounds();int h=Math.min(r.height,6);Rect rail=new Rect(r.x,r.y+(r.height-h)/2,r.width,h);
        if(focused())b.roundedRect(r,3,t.primary);
        b.roundedRect(rail,3,t.border);int filled=(int)Math.round(rail.width*progress);
        if(filled>0)b.roundedRect(new Rect(rail.x,rail.y,filled,h),3,t.accent);
    }
}
