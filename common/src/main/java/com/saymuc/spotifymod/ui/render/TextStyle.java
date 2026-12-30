package com.saymuc.spotifymod.ui.render;

/** Semantic style shared across platforms. Actual glyph assets are owned by the backend. */
public final class TextStyle {
    public final int size, color;
    public final boolean bold;
    public TextStyle(int size, int color, boolean bold) {
        if (size <= 0) throw new IllegalArgumentException("invalid text size");
        this.size = size; this.color = color; this.bold = bold;
    }
}
