package com.saymuc.spotifymod.ui.core;

import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Retained component. All mutation and dispatch occur on the owning UI thread. */
public abstract class UiNode {
    private final List<UiNode> children = new ArrayList<>();
    private final List<UiNode> view = Collections.unmodifiableList(children);
    private UiNode parent;
    private Rect bounds = Rect.EMPTY;
    private boolean visible = true, enabled = true, dirty = true;
    private boolean hovered, pressed, focused;
    private int weight = 1;

    public final List<UiNode> children() { return view; }
    public final UiNode parent() { return parent; }
    public final Rect bounds() { return bounds; }
    public final boolean visible() { return visible; }
    public final boolean enabled() { return enabled; }
    public final boolean hovered() { return hovered; }
    public final boolean pressed() { return pressed; }
    public final boolean focused() { return focused; }
    public final int weight() { return weight; }
    public final void setWeight(int value) {
        if (value < 1) throw new IllegalArgumentException("weight must be positive");
        if (weight != value) { weight = value; invalidateLayout(); }
    }
    public final void setVisible(boolean value) {
        if (visible != value) { visible = value; invalidateLayout(); }
    }
    public final void setEnabled(boolean value) { enabled = value; }

    public final void add(UiNode child) {
        Objects.requireNonNull(child, "child");
        if (child.parent != null) throw new IllegalArgumentException("already attached");
        for (UiNode n = this; n != null; n = n.parent)
            if (n == child) throw new IllegalArgumentException("component cycle");
        children.add(child); child.parent = this; invalidateLayout();
    }
    /** Reorder existing children without detaching their focus/capture state. */
    protected final void orderChildren(java.util.Comparator<UiNode> order) { children.sort(order); }
    public final boolean remove(UiNode child) {
        if (!children.remove(child)) return false;
        child.parent = null;
        invalidateLayout();
        return true;
    }
    public final void invalidateLayout() {
        dirty = true;
        if (parent != null && !parent.dirty) parent.invalidateLayout();
    }
    public final void layout(Rect next) {
        if (!dirty && bounds.equals(next)) return;
        bounds = Objects.requireNonNull(next, "bounds");
        dirty = false;
        layoutChildren();
    }
    protected void layoutChildren() {
        for (UiNode child : children) if (child.visible) child.layout(bounds);
    }

    /** Every node clips descendants to its bounds. No input dispatch or commands here. */
    public final void render(UiRenderBackend backend, Theme theme, Rect clip) {
        if (!visible || bounds.empty()) return;
        Rect intersection = bounds.intersect(clip);
        if (intersection.empty()) return;
        backend.pushClip(intersection);
        try {
            draw(backend, theme);
            for (int i = 0; i < children.size(); i++) children.get(i).render(backend, theme, intersection);
        } finally { backend.popClip(); }
    }
    protected abstract void draw(UiRenderBackend backend, Theme theme);
    /** Internal sub-clips (e.g. text carets) must not escape a scrolled ancestor. */
    protected final Rect clipToAncestors(Rect area){
        for(UiNode node=this;node!=null;node=node.parent)area=area.intersect(node.bounds);
        return area;
    }
    public void pointerDown(double x,double y) { }
    public void pointerMove(double x,double y) { }
    public void pointerCancel() { }
    public void pointerRelease(double x,double y,boolean inside){if(inside)pointerActivate();}
    public boolean paste(String text) { return false; }
    public String selectionForClipboard() { return null; }
    public boolean cutSelection() { return false; }
    public boolean scroll(double rows) { return false; }
    /** Scroll containers can reveal a retained descendant before keyboard focus is assigned. */
    public boolean canRevealDescendant() { return false; }
    public void revealDescendant(UiNode descendant) { }
    public boolean focusable() { return false; }
    public void activate() { }
    public void pointerActivate(){activate();}
    public boolean textInput(int codePoint) { return false; }
    public boolean keyInput(int key, boolean shift, boolean control) { return false; }

    // The scene is the sole owner of transient input state.
    final void hovered(boolean value) { hovered = value; }
    final void pressed(boolean value) { pressed = value; }
    final void focused(boolean value) { focused = value; }
}
