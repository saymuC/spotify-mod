package com.saymuc.spotifymod.ui.layout;

/** Fixed-height virtual list geometry, including partially visible first/last rows. */
public final class VirtualRange {
    public final int first, endExclusive;
    public final long scroll, contentHeight;
    public VirtualRange(int count, int rowHeight, int viewportHeight, long requestedScroll) {
        if (count < 0 || rowHeight <= 0 || viewportHeight < 0) throw new IllegalArgumentException("invalid list geometry");
        contentHeight = (long) count * rowHeight;
        scroll = Math.max(0, Math.min(requestedScroll, Math.max(0, contentHeight - viewportHeight)));
        first = viewportHeight == 0 ? 0 : (int) Math.min(count, scroll / rowHeight);
        endExclusive = viewportHeight == 0 ? 0 : (int) Math.min(count, (scroll + viewportHeight + rowHeight - 1) / rowHeight);
    }
}
