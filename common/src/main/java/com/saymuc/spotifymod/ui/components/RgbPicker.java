package com.saymuc.spotifymod.ui.components;

import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.input.UiKey;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.function.IntConsumer;

/** Independent RGB channels, keyboard and pointer input, exact 8-bit values. */
public final class RgbPicker extends UiNode {
    private final IntConsumer changed;
    private final Label value=new Label("",Label.Role.BODY).fit();
    private final Channel[] channels={new Channel(16,"R"),new Channel(8,"G"),new Channel(0,"B")};
    private int rgb=0xffffff;
    public RgbPicker(IntConsumer changed){
        this.changed=java.util.Objects.requireNonNull(changed);
        add(value);for(Channel c:channels)add(c);setColor(rgb);
    }
    public int color(){return rgb;}
    public void setColor(int value){rgb=value&0xffffff;this.value.setText(hex(rgb));}
    public static String hex(int color){return String.format(java.util.Locale.ROOT,"#%06X",color&0xffffff);}
    private void commit(int shift,int value){
        int next=(rgb&~(255<<shift))|(Math.max(0,Math.min(255,value))<<shift);
        if(next!=rgb){setColor(next);changed.accept(next);}
    }
    @Override protected void layoutChildren(){
        Rect r=bounds();int h=Math.min(24,r.height/4);
        value.layout(new Rect(r.x+28,r.y,Math.max(0,r.width-28),h));
        for(int i=0;i<channels.length;i++)channels[i].layout(new Rect(r.x,r.y+(i+1)*h,r.width,h));
    }
    @Override protected void draw(UiRenderBackend b,Theme t){
        b.roundedRect(new Rect(bounds().x,bounds().y,Math.min(24,bounds().width),Math.min(18,bounds().height/4)),3,0xff000000|rgb);
    }
    private final class Channel extends UiNode {
        private final int shift;
        private final String name;
        private int pending=-1;
        Channel(int shift,String name){this.shift=shift;this.name=name;}
        private int current(){return rgb>>shift&255;}
        private Rect rail(){
            Rect r=bounds();int start=Math.min(48,r.width/2);
            return new Rect(r.x+start,r.y+5,Math.max(0,r.width-start-4),Math.max(0,r.height-10));
        }
        private int at(double x){Rect r=rail();return (int)Math.round(255*Math.max(0,Math.min(1,(x-r.x)/Math.max(1,r.width-1))));}
        @Override public boolean focusable(){return enabled();}
        @Override public void pointerDown(double x,double y){pending=at(x);}
        @Override public void pointerMove(double x,double y){if(pending>=0)pending=at(x);}
        @Override public void pointerCancel(){pending=-1;}
        @Override public void pointerRelease(double x,double y,boolean inside){if(pending>=0){pending=-1;commit(shift,at(x));}}
        @Override public boolean keyInput(int key,boolean shiftHeld,boolean control){
            int step=shiftHeld?16:1;
            if(key==UiKey.LEFT)commit(shift,current()-step);
            else if(key==UiKey.RIGHT)commit(shift,current()+step);
            else if(key==UiKey.HOME)commit(shift,0);
            else if(key==UiKey.END)commit(shift,255);
            else return false;
            return true;
        }
        @Override protected void draw(UiRenderBackend b,Theme t){
            Rect r=rail();int n=pending<0?current():pending;
            b.text(name+" "+n,bounds().x,bounds().y+3,t.body);
            if(r.empty())return;
            if(focused())b.roundedRect(r,3,t.primary);
            Rect bar=r.inset(2);b.roundedRect(bar,2,t.border);
            int filled=(int)Math.round(bar.width*n/255.0);
            if(filled>0)b.rect(new Rect(bar.x,bar.y,filled,bar.height),0xff000000|(255<<shift));
            int marker=Math.min(Math.max(0,r.width-2),(int)Math.round(r.width*n/255.0));
            b.rect(new Rect(r.x+marker,r.y,Math.min(2,r.width),r.height),t.primary);
        }
    }
}
