package com.saymuc.spotifymod.ui.components;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.IdentityHashMap;
import java.util.Map;
/** Small form layout with fixed heights and persistent scroll. No offscreen painting. */
public final class ScrollColumn extends UiNode {
    private final Map<UiNode,Integer> heights=new IdentityHashMap<>();
    private int offset, total;
    public void append(UiNode child,int height){if(height<1)throw new IllegalArgumentException();add(child);heights.put(child,height);}
    @Override protected void layoutChildren(){
        total=0;for(UiNode n:children())if(n.visible())total+=heights.get(n)+4;
        offset=Math.max(0,Math.min(offset,Math.max(0,total-bounds().height)));
        int y=bounds().y-offset;
        for(UiNode n:children())if(n.visible()){int h=heights.get(n);n.layout(new Rect(bounds().x,y,bounds().width,h));y+=h+4;}
    }
    @Override public boolean scroll(double rows){
        int next=(int)Math.max(0,Math.min(Math.max(0,total-bounds().height),offset-Math.round(rows*30)));
        if(next==offset)return false;offset=next;invalidateLayout();return true;
    }
    @Override protected void draw(UiRenderBackend b,Theme t){}
}
