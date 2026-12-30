package com.saymuc.spotifymod.ui.render;

import com.saymuc.spotifymod.ui.layout.Rect;

/** Backend receives logical coordinates. Clip/transform pairs must restore prior platform state.
 * Implementations consume prepared assets only; no blocking IO, domain commands or network. */
public interface UiRenderBackend {
    /** Native game widget skin. The retained scene still owns input and focus. */
    default boolean nativeButton(Rect bounds,String label,boolean active,boolean highlighted,boolean selected){return false;}
    default boolean nativeControls(){return false;}
    void pushTransform();
    void popTransform();
    void translate(float x, float y);
    void scale(float scale);
    void rect(Rect bounds, int argb);
    void roundedRect(Rect bounds, int radius, int argb);
    void gradient(Rect bounds, int topArgb, int bottomArgb);
    void text(String text, int x, int y, TextStyle style);
    int textWidth(String text, TextStyle style);
    int lineHeight(TextStyle style);
    /** Handle is an opaque, already loaded asset identifier, never a URL. */
    void image(String handle, Rect bounds);
    void pushClip(Rect bounds);
    void popClip();
}
