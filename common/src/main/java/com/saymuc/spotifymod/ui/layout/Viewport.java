package com.saymuc.spotifymod.ui.layout;

/** Converts screen GUI coordinates to independent UI coordinates. No Minecraft dependency. */
public final class Viewport {
    public enum Breakpoint { COMPACT, INTERMEDIATE, WIDE }
    public final double scale;
    public final Rect bounds;

    public Viewport(int guiWidth, int guiHeight, double requestedScale) {
        if (guiWidth < 0 || guiHeight < 0 || !Double.isFinite(requestedScale))
            throw new IllegalArgumentException("invalid viewport");
        scale = Math.max(.75, Math.min(1.5, requestedScale));
        bounds = new Rect(0, 0, (int) Math.floor(guiWidth / scale), (int) Math.floor(guiHeight / scale));
    }
    public double logicalX(double x) { return x / scale; }
    public double logicalY(double y) { return y / scale; }
    public Breakpoint breakpoint() {
        return bounds.width < 480 ? Breakpoint.COMPACT :
                bounds.width < 760 ? Breakpoint.INTERMEDIATE : Breakpoint.WIDE;
    }
}
