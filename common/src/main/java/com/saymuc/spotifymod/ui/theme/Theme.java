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
    /** Classic player palette, shared by both loaders; retain the modern theme for opt-in player. */
    public static final Theme CLASSIC_MENU = new Theme(0xff1a2228, 0xff202a30, 0xff454f56,
            0xff66747b, 0xff65d6a4, 0xfff5f7f8, 0xffbfc8cc, 0xffffc04d, 0xffa33d49,2,10,12);
    public static Theme playerMenu(){return Boolean.getBoolean("spotify.ui.sharedPlayer")?DEFAULT:CLASSIC_MENU;}
    public final int radius, primaryButton;
    public final TextStyle primaryButtonText, dangerButtonText;
    public final int background, surface, elevated, border, accent, primary, secondary, warning, danger;
    public final TextStyle body, muted, heading, onAccent;
    public Theme(int background, int surface, int elevated, int border, int accent,
                 int primary, int secondary, int warning, int danger) {
        this(background,surface,elevated,border,accent,primary,secondary,warning,danger,RADIUS,12,16);
    }
    private Theme(int background,int surface,int elevated,int border,int accent,int primary,int secondary,int warning,int danger,int radius,int size,int titleSize){
        this.radius=radius;this.primaryButton=radius==RADIUS?accent:elevated;
        this.background=background; this.surface=surface; this.elevated=elevated; this.border=border;
        this.accent=accent; this.primary=primary; this.secondary=secondary; this.warning=warning; this.danger=danger;
        body=new TextStyle(size,primary,false); muted=new TextStyle(size,secondary,false);
        heading=new TextStyle(titleSize,primary,true); onAccent=new TextStyle(size,background,true);
        primaryButtonText=radius==RADIUS?onAccent:new TextStyle(size,accent,true);
        dangerButtonText=radius==RADIUS?onAccent:new TextStyle(size,primary,true);
    }
}
