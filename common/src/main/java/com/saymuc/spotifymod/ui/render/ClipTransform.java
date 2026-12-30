package com.saymuc.spotifymod.ui.render;

import com.saymuc.spotifymod.ui.layout.Rect;
import java.util.ArrayDeque;
import java.util.Deque;

/** Positive uniform transform and framebuffer conversion for an unrotated UI. */
public final class ClipTransform {
    private double x,y,scale=1;
    private final Deque<double[]> stack=new ArrayDeque<>();
    public void push(){stack.push(new double[]{x,y,scale});}
    public void pop(){double[] state=stack.pop();x=state[0];y=state[1];scale=state[2];}
    public void translate(float dx,float dy){x+=dx*scale;y+=dy*scale;}
    public void scale(float value){if(!Float.isFinite(value)||value<=0)throw new IllegalArgumentException("invalid scale");scale*=value;}
    public Rect framebuffer(Rect r,int width,int height,double guiScale){
        int l=(int)Math.floor((x+r.x*scale)*guiScale), t=(int)Math.floor((y+r.y*scale)*guiScale);
        int right=(int)Math.ceil((x+r.right()*scale)*guiScale), bottom=(int)Math.ceil((y+r.bottom()*scale)*guiScale);
        return new Rect(l,height-bottom,Math.max(0,right-l),Math.max(0,bottom-t)).intersect(new Rect(0,0,width,height));
    }
}
