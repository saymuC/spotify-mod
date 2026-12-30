package com.saymuc.spotifymod.ui.components;

import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.render.TextStyle;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.Objects;

public final class Label extends UiNode {
    public enum Role { BODY, MUTED, HEADING }
    private String text;
    private final Role role;
    private boolean fit;
    private String cachedText,cachedFit;
    private int cachedWidth;
    private TextStyle cachedStyle;
    public Label(String text, Role role) { this.text = Objects.requireNonNull(text); this.role = Objects.requireNonNull(role); }
    public void setText(String text) { this.text = Objects.requireNonNull(text); }
    public Label fit(){fit=true;return this;}
    @Override protected void draw(UiRenderBackend backend, Theme theme) {
        TextStyle style = role == Role.HEADING ? theme.heading : role == Role.MUTED ? theme.muted : theme.body;
        if(fit){
            if(!text.equals(cachedText)||cachedWidth!=bounds().width||cachedStyle!=style){
                cachedText=text;cachedWidth=bounds().width;cachedStyle=style;
                cachedFit=com.saymuc.spotifymod.ui.typography.TextFlow.fit(text,cachedWidth,s->backend.textWidth(s,style));
            }
            backend.text(cachedFit,bounds().x,bounds().y,style);
        }else backend.text(text, bounds().x, bounds().y, style);
    }
}
