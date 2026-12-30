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
    public Label(String text, Role role) { this.text = Objects.requireNonNull(text); this.role = Objects.requireNonNull(role); }
    public void setText(String text) { this.text = Objects.requireNonNull(text); }
    @Override protected void draw(UiRenderBackend backend, Theme theme) {
        TextStyle style = role == Role.HEADING ? theme.heading : role == Role.MUTED ? theme.muted : theme.body;
        backend.text(text, bounds().x, bounds().y, style);
    }
}
