package com.saymuc.spotifymod.ui.components;

import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;

/** Row/column distributing remaining space by positive weights, with deterministic rounding. */
public final class Flex extends UiNode {
    private final boolean row;
    private final int padding, gap;
    public Flex(boolean row, int padding, int gap) {
        if (padding < 0 || gap < 0) throw new IllegalArgumentException("negative spacing");
        this.row = row; this.padding = padding; this.gap = gap;
    }
    @Override protected void layoutChildren() {
        Rect area = bounds().inset(padding);
        int count = 0;
        long totalWeight = 0;
        for (UiNode child : children()) if (child.visible()) { count++; totalWeight += child.weight(); }
        if (count == 0) return;
        int axis = row ? area.width : area.height;
        int actualGap = count == 1 ? 0 : Math.min(gap, axis / (count - 1));
        int available = axis - actualGap * (count - 1);
        int pos = row ? area.x : area.y, allocated = 0;
        long consumed = 0;
        for (UiNode child : children()) {
            if (!child.visible()) continue;
            consumed += child.weight();
            int end = (int) ((long) available * consumed / totalWeight);
            int size = end - allocated;
            child.layout(row ? new Rect(pos, area.y, size, area.height) :
                    new Rect(area.x, pos, area.width, size));
            allocated = end; pos += size + actualGap;
        }
    }
    @Override protected void draw(UiRenderBackend backend, Theme theme) { }
}
