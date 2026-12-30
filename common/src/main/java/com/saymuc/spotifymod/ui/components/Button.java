package com.saymuc.spotifymod.ui.components;

import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.TextStyle;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.Objects;

/** Shared visual states and release-to-activate behavior. */
public final class Button extends UiNode {
    public enum Kind { PRIMARY, SECONDARY, DANGER }
    private String label;
    private final Kind kind;
    private final Runnable action;
    private boolean loading, selected;
    private String measuredLabel, fittedLabel;
    private int measuredWidth;
    private TextStyle measuredStyle;
    public Button(String label, Kind kind, Runnable action) {
        this.label = Objects.requireNonNull(label); this.kind = Objects.requireNonNull(kind);
        this.action = Objects.requireNonNull(action);
    }
    public String label(){return label;}
    public void setLabel(String label) { this.label = Objects.requireNonNull(label); }
    public void setLoading(boolean value) { loading = value; }
    public void setSelected(boolean value) { selected = value; }
    @Override public boolean focusable() { return enabled() && !loading; }
    @Override public void activate() { if (focusable()) action.run(); }
    @Override protected void draw(UiRenderBackend backend, Theme theme) {
        Rect b = bounds();
        boolean active = focusable();
        if(backend.nativeButton(b,loading?"…":label,active,hovered()||pressed()||focused(),selected))return;
        int color = !active ? theme.surface : kind == Kind.PRIMARY ? theme.primaryButton :
                kind == Kind.DANGER ? theme.danger : theme.elevated;
        if (active && pressed()) color = shade(color, kind == Kind.DANGER ? .90 : .80);
        else if (active && hovered()) color = shade(color, kind == Kind.DANGER ? .95 : .90);
        if (focused() || selected) {
            backend.roundedRect(b, theme.radius, focused() || kind == Kind.PRIMARY ? theme.primary : theme.accent);
            b = b.inset(2);
        }
        if(theme.radius!=Theme.RADIUS){
            backend.roundedRect(b,theme.radius,theme.border);
            b=b.inset(1);
        }
        backend.roundedRect(b, theme.radius, color);
        TextStyle style = !active ? theme.muted : kind == Kind.SECONDARY ? theme.body : kind == Kind.PRIMARY ? theme.primaryButtonText : theme.dangerButtonText;
        String text = loading ? "…" : label;
        int available=Math.max(0,b.width-4);
        if(!text.equals(measuredLabel)||available!=measuredWidth||style!=measuredStyle){
            measuredLabel=text;measuredWidth=available;measuredStyle=style;
            fittedLabel=com.saymuc.spotifymod.ui.typography.TextFlow.fit(text,available,v->backend.textWidth(v,style));
        }
        text=fittedLabel;
        backend.text(text, b.x + Math.max(0, (b.width - backend.textWidth(text, style)) / 2),
                b.y + Math.max(0, (b.height - backend.lineHeight(style)) / 2), style);
    }
    private static int shade(int color, double factor) {
        return (color & 0xff000000) | ((int)(((color >>> 16)&255)*factor)<<16)
                | ((int)(((color >>> 8)&255)*factor)<<8) | (int)((color&255)*factor);
    }
}
