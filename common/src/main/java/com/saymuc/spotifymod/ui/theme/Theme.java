package com.saymuc.spotifymod.ui.theme;

import com.saymuc.spotifymod.ui.render.TextStyle;

/** Immutable semantic palette; colors are ARGB, not platform-specific values. */
public final class Theme {
    public static final int XS=4, SM=8, MD=12, LG=16, XL=24, XXL=32;
    public static final int RADIUS=8, BUTTON_HEIGHT=28;
    public static final Theme DEFAULT = new Theme(0xff101214, 0xff191c20, 0xff24282e,
            0xff353b43, 0xff1ed760, 0xfff5f7fa, 0xffaab2bf, 0xfff4b860, 0xfff06470);
    public static final Theme HIGH_CONTRAST = new Theme(0xff000000, 0xff101010, 0xff222222,
            0xffb0b0b0, 0xff57ff8b, 0xffffffff, 0xffdddddd, 0xffffd778, 0xffff8c95);
    public final int background, surface, elevated, border, accent, primary, secondary, warning, danger;
    public final TextStyle body, muted, heading, onAccent;
    public Theme(int background, int surface, int elevated, int border, int accent,
                 int primary, int secondary, int warning, int danger) {
        this.background=background; this.surface=surface; this.elevated=elevated; this.border=border;
        this.accent=accent; this.primary=primary; this.secondary=secondary; this.warning=warning; this.danger=danger;
        body=new TextStyle(12,primary,false); muted=new TextStyle(12,secondary,false);
        heading=new TextStyle(16,primary,true); onAccent=new TextStyle(12,background,true);
    }
}
