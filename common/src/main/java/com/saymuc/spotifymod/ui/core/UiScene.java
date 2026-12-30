package com.saymuc.spotifymod.ui.core;

import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.layout.Viewport;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Owns one retained tree, pointer capture and keyboard focus. Screen close is a UI-only operation. */
public final class UiScene {
    private final UiNode root;
    private UiNode hover, capture, focus;
    private Viewport viewport;
    private boolean closed;
    public UiScene(UiNode root) {
        this.root = Objects.requireNonNull(root);
        if (root.parent() != null) throw new IllegalArgumentException("root already attached");
    }
    public void resize(int width, int height, double scale) {
        if (closed) return;
        cancelCapture();
        viewport = new Viewport(width, height, scale);
        prepare();
    }
    private boolean prepare() {
        if (closed || viewport == null) return false;
        root.layout(viewport.bounds);
        if (!usable(hover)) setHover(null);
        if (!usable(capture)) cancelCapture();
        if (!usable(focus)) setFocus(null);
        return true;
    }
    public void render(UiRenderBackend backend, Theme theme) {
        if (!prepare()) return;
        backend.pushTransform();
        try {
            backend.scale((float) viewport.scale);
            root.render(backend, theme, viewport.bounds);
        } finally { backend.popTransform(); }
    }
    private boolean usable(UiNode node) {
        if (node == null || !node.focusable()) return false;
        Rect area = viewport.bounds;
        for (UiNode n = node; n != null; n = n.parent()) {
            if (!n.visible() || !n.enabled()) return false;
            area = area.intersect(n.bounds());
            if (area.empty()) return false;
            if (n == root) return true;
        }
        return false;
    }
    private UiNode hit(UiNode node, double x, double y) {
        if (!node.visible() || !node.enabled() || !node.bounds().contains(x, y)) return null;
        List<UiNode> children = node.children();
        for (int i = children.size() - 1; i >= 0; i--) {
            UiNode target = hit(children.get(i), x, y);
            if (target != null) return target;
        }
        return node.focusable() ? node : null;
    }
    private UiNode target(double x, double y) { return hit(root, viewport.logicalX(x), viewport.logicalY(y)); }
    private void setHover(UiNode next) {
        if (hover != null) hover.hovered(false);
        hover = next; if (hover != null) hover.hovered(true);
    }
    private void setFocus(UiNode next) {
        if (focus != null) focus.focused(false);
        focus = next; if (focus != null) focus.focused(true);
    }
    private void cancelCapture() {
        if (capture != null) {capture.pressed(false);capture.pointerCancel();}
        capture = null;
    }
    public boolean mouseMove(double x, double y) {
        if (!prepare()) return false;
        setHover(target(x, y)); if(capture!=null)capture.pointerMove(viewport.logicalX(x),viewport.logicalY(y));return hover != null || capture != null;
    }
    public boolean mouseDown(double x, double y, int button) {
        if (button != 0 || !prepare()) return false;
        if (capture != null) return true; // duplicate press cannot replace capture
        UiNode next = target(x, y);
        setHover(next); setFocus(next);
        capture = next;
        if (capture != null) {
            capture.pressed(true);
            capture.pointerDown(viewport.logicalX(x),viewport.logicalY(y));
        }
        return capture != null;
    }
    public boolean mouseUp(double x, double y, int button) {
        if (button != 0 || !prepare()) return false;
        UiNode next = target(x, y), pressed = capture;
        capture=null;if(pressed!=null)pressed.pressed(false);setHover(next);
        if(pressed!=null&&usable(pressed))pressed.pointerRelease(viewport.logicalX(x),viewport.logicalY(y),pressed==next);
        return pressed != null;
    }
    /** Keyboard adapters call once per physical press, not per repeat, for activation. */
    public boolean enter() {
        if (!prepare() || focus == null) return false;
        focus.activate(); return true;
    }
    public boolean tab(boolean backwards) {
        if (!prepare()) return false;
        List<UiNode> nodes = new ArrayList<>();
        collect(root, nodes);
        if (nodes.isEmpty()) return false;
        int i = nodes.indexOf(focus);
        int start = i < 0 ? (backwards ? 0 : -1) : i;
        for(int step=1;step<=nodes.size();step++){
            int index=Math.floorMod(start+(backwards?-step:step),nodes.size());
            if(focusNode(nodes.get(index)))return true;
        }
        return false;
    }
    private void collect(UiNode n, List<UiNode> nodes) {
        if (!n.visible() || !n.enabled()) return;
        if (n.focusable() && (usable(n) || revealable(n))) nodes.add(n);
        for (UiNode child : n.children()) collect(child, nodes);
    }
    private boolean revealable(UiNode node){
        if(node.bounds().empty())return false;
        for(UiNode n=node.parent();n!=null;n=n.parent())if(n.canRevealDescendant())return true;
        return false;
    }
    /** Includes fully clipped controls in retained scroll forms without focusing invisible nodes. */
    public boolean focusNode(UiNode node){
        if(!prepare()||node==null||!node.focusable())return false;
        List<UiNode> parents=new ArrayList<>();
        for(UiNode n=node;n!=null;n=n.parent()){
            if(!n.visible()||!n.enabled())return false;
            if(n==root)break;
            if(n.parent()==null)return false;
            if(n.parent().canRevealDescendant())parents.add(n.parent());
        }
        for(UiNode parent:parents){
            parent.revealDescendant(node);
            root.layout(viewport.bounds);
        }
        if(!usable(node))return false;
        if(!usable(hover))setHover(null);
        if(!usable(capture))cancelCapture();
        setFocus(node);return true;
    }
    public boolean textInput(int codePoint) {
        return prepare() && focus != null && Character.isValidCodePoint(codePoint) && focus.textInput(codePoint);
    }
    public boolean keyInput(int key, boolean shift, boolean control) {
        return prepare() && focus != null && focus.keyInput(key, shift, control);
    }
    public boolean paste(String text) {return prepare()&&focus!=null&&focus.paste(text);}
    public String selectionForClipboard(){return prepare()&&focus!=null?focus.selectionForClipboard():null;}
    public boolean cutSelection(){return prepare()&&focus!=null&&focus.cutSelection();}
    public boolean scroll(double screenX,double screenY,double rows) {
        if (!prepare() || !Double.isFinite(rows) || rows==0) return false;
        return scroll(root,viewport.logicalX(screenX),viewport.logicalY(screenY),rows);
    }
    private boolean scroll(UiNode n,double x,double y,double rows) {
        if (!n.visible() || !n.enabled() || !n.bounds().contains(x,y)) return false;
        List<UiNode> children=n.children();
        for(int i=children.size()-1;i>=0;i--) if(scroll(children.get(i),x,y,rows)) return true;
        return n.scroll(rows);
    }
    public boolean typing(){return prepare()&&focus instanceof com.saymuc.spotifymod.ui.components.TextField;}
    public void close() {
        cancelCapture(); setHover(null); setFocus(null); closed = true;
    }
}
