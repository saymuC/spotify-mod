package com.saymuc.spotifymod.ui.render;

import com.saymuc.spotifymod.ui.layout.Rect;

/** Deterministic integer geometry shared by both renderers. Nonoverlapping bands avoid double alpha. */
public final class ShapeRenderer {
    private ShapeRenderer(){}
    public static void rounded(UiRenderBackend backend,Rect r,int radius,int color){
        if(r.empty())return;
        int rad=Math.max(0,Math.min(radius,Math.min(r.width,r.height)/2));
        if(rad==0){backend.rect(r,color);return;}
        for(int i=0;i<rad;i++){
            double dy=rad-i-.5;
            int inset=Math.max(0,(int)Math.ceil(rad-Math.sqrt(rad*(double)rad-dy*dy)-.5));
            backend.rect(new Rect(r.x+inset,r.y+i,r.width-2*inset,1),color);
            backend.rect(new Rect(r.x+inset,r.bottom()-i-1,r.width-2*inset,1),color);
        }
        if(r.height>2*rad)backend.rect(new Rect(r.x,r.y+rad,r.width,r.height-2*rad),color);
    }
    public static int blend(int a,int b,double t){
        double n=Math.max(0,Math.min(1,t));
        int out=0;
        for(int shift=0;shift<32;shift+=8){int x=a>>>shift&255,y=b>>>shift&255;out|=(int)Math.round(x+(y-x)*n)<<shift;}
        return out;
    }
}
