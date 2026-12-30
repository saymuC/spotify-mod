package com.saymuc.spotifymod.ui.components;

import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.layout.VirtualRange;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntFunction;

/** Fixed-row retained virtualization. Only currently visible indices have component instances. */
public final class VirtualList extends UiNode {
    private final int rowHeight;
    private final IntFunction<UiNode> factory;
    private final Map<Integer,UiNode> rows=new LinkedHashMap<>();
    private int count;
    private long offset;
    public VirtualList(int rowHeight,int count,IntFunction<UiNode> factory){
        if(rowHeight<=0||count<0)throw new IllegalArgumentException();
        this.rowHeight=rowHeight;this.count=count;this.factory=Objects.requireNonNull(factory);
    }
    public long offset(){return offset;}
    /** Call when data changes, not during render. Preserve numeric scroll, reset row bindings. */
    public void refresh(int count){
        if(count<0)throw new IllegalArgumentException();
        this.count=count;
        for(UiNode row:new ArrayList<>(rows.values()))remove(row);
        rows.clear();invalidateLayout();
    }
    public void scrollTo(long pixels){offset=pixels;invalidateLayout();}
    @Override public boolean scroll(double rows){if(bounds().empty())return false;
        long next=new VirtualRange(count,rowHeight,bounds().height,offset+Math.round(-rows*rowHeight)).scroll;
        if(next==offset)return false;
        scrollTo(next);return true;
    }
    @Override protected void layoutChildren(){
        Rect r=bounds();
        VirtualRange range=new VirtualRange(count,rowHeight,r.height,offset);
        offset=range.scroll;
        // Remove obsolete rows before adding missing ones. Keep retained rows in visual/index order.
        for(Integer index:new ArrayList<>(rows.keySet()))if(index<range.first||index>=range.endExclusive)remove(rows.remove(index));
        for(int i=range.first;i<range.endExclusive;i++){
            UiNode row=rows.get(i);
            if(row==null){row=Objects.requireNonNull(factory.apply(i));rows.put(i,row);add(row);}
            row.layout(new Rect(r.x,r.y+(int)((long)i*rowHeight-offset),r.width,rowHeight));
        }
        orderChildren((a,b)->Integer.compare(a.bounds().y,b.bounds().y));
    }
    @Override protected void draw(UiRenderBackend b,Theme t){}
}
