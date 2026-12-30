package com.saymuc.spotifymod.ui.components;

import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.input.UiKey;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.render.TextStyle;
import com.saymuc.spotifymod.ui.typography.SharedFont;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

/** Code-point-safe single-line input with selection and optional masking.
 * No clipboard or domain access; a host can provide those explicitly in a later adapter. */
public final class TextField extends UiNode {
    private final int maxCodePoints;
    private final boolean masked;
    private final IntPredicate accepts;
    private final Consumer<String> changed;
    private String value = "", placeholder="";
    private int caret, anchor;
    private Runnable submit=()->{};
    private java.util.function.ToIntFunction<String> measure=s->SharedFont.width(s,Theme.DEFAULT.body);
    public TextField(int limit, boolean masked, IntPredicate accepts, Consumer<String> changed) {
        if (limit < 1) throw new IllegalArgumentException("invalid max length");
        this.maxCodePoints = limit; this.masked = masked;
        this.accepts = Objects.requireNonNull(accepts); this.changed = Objects.requireNonNull(changed);
    }
    public String value() { return value; }
    public void setPlaceholder(String value){placeholder=Objects.requireNonNull(value);}
    public void onSubmit(Runnable action){submit=Objects.requireNonNull(action);}
    @Override public void activate(){if(enabled())submit.run();}
    @Override public void pointerActivate(){}
    public void setValue(String next) {
        Objects.requireNonNull(next);
        if (next.codePointCount(0, next.length()) > maxCodePoints || !next.codePoints().allMatch(this::allowed))
            throw new IllegalArgumentException("invalid text");
        value = next; caret = anchor = value.length();
    }
    @Override public boolean focusable() { return enabled(); }
    private boolean allowed(int cp) {
        return Character.isValidCodePoint(cp) && !(cp >= 0xd800 && cp <= 0xdfff)
                && !Character.isISOControl(cp) && accepts.test(cp);
    }
    private int start() { return Math.min(caret, anchor); }
    private int end() { return Math.max(caret, anchor); }
    private boolean replace(int start, int end, String replacement) {
        String next = value.substring(0, start) + replacement + value.substring(end);
        if (next.codePointCount(0, next.length()) > maxCodePoints) return false;
        caret = anchor = start + replacement.length();
        if (!next.equals(value)) { value = next; changed.accept(value); }
        return true;
    }
    @Override public void pointerDown(double x,double y){
        Rect inner=inner(bounds());
        int currentWidth=measure.applyAsInt(display(value.substring(0,caret)));
        double local=x-inner.x+Math.max(0,currentWidth-inner.width+1);
        int at=0, width=0;
        while(at<value.length()){
            int cp=value.codePointAt(at);
            int advance=measure.applyAsInt(display(new String(Character.toChars(cp))));
            if(local<width+advance/2.0)break;
            width+=advance;at+=Character.charCount(cp);
        }
        caret=anchor=at;
    }
    @Override public boolean paste(String text){
        if(!enabled()||text==null||text.length()>(long)maxCodePoints*2||
                !text.codePoints().allMatch(this::allowed))return false;
        return replace(start(),end(),text);
    }
    @Override public String selectionForClipboard(){return masked||!enabled()||caret==anchor?null:value.substring(start(),end());}
    @Override public boolean cutSelection(){
        return !masked&&enabled()&&caret!=anchor&&replace(start(),end(),"");
    }
    @Override public boolean textInput(int cp) {
        if (!enabled() || !allowed(cp)) return false;
        return replace(start(), end(), new String(Character.toChars(cp)));
    }
    @Override public boolean keyInput(int key, boolean shift, boolean control) {
        if (!enabled()) return false;
        switch (key) {
            case UiKey.SELECT_ALL: anchor = 0; caret = value.length(); return true;
            case UiKey.BACKSPACE:
                if (caret != anchor) return replace(start(), end(), "");
                return caret == 0 || replace(value.offsetByCodePoints(caret, -1), caret, "");
            case UiKey.DELETE:
                if (caret != anchor) return replace(start(), end(), "");
                return caret == value.length() || replace(caret, value.offsetByCodePoints(caret, 1), "");
            case UiKey.LEFT:
                caret = !shift && caret != anchor ? start() : caret == 0 ? 0 : value.offsetByCodePoints(caret, -1); break;
            case UiKey.RIGHT:
                caret = !shift && caret != anchor ? end() : caret == value.length() ? caret : value.offsetByCodePoints(caret, 1); break;
            case UiKey.HOME: caret = 0; break;
            case UiKey.END: caret = value.length(); break;
            default: return false;
        }
        if (!shift) anchor = caret;
        return true;
    }
    private String display(String text) {
        if (!masked) return text;
        StringBuilder out = new StringBuilder();
        for (int i = 0, count = text.codePointCount(0, text.length()); i < count; i++) out.append('•');
        return out.toString();
    }
    // Horizontal padding must not shrink the vertical text clip to three pixels
    // in the 19px catalogue field (or crop ascenders and descenders).
    private static Rect inner(Rect b){
        int dx=Math.min(Theme.SM,b.width/2),dy=Math.min(2,b.height/2);
        return new Rect(b.x+dx,b.y+dy,b.width-2*dx,b.height-2*dy);
    }
    @Override protected void draw(UiRenderBackend backend, Theme theme) {
        measure=s->backend.textWidth(s,theme.body);
        Rect b = bounds();
        if(backend.nativeControls()){
            backend.rect(b,focused()?0xffffffff:0xffa0a0a0);backend.rect(b.inset(1),0xff000000);
        }else{
            backend.roundedRect(b, theme.radius, focused() ? theme.primary : theme.border);
            backend.roundedRect(b.inset(1), theme.radius, theme.surface);
        }
        Rect inner = inner(b);
        if (inner.empty()) return;
        String text = display(value);
        int caretX = backend.textWidth(display(value.substring(0, caret)), theme.body);
        int offset = Math.max(0, caretX - inner.width + 1);
        int x = inner.x - offset, y = b.y + Math.max(0, (b.height - backend.lineHeight(theme.body)) / 2);
        backend.pushClip(clipToAncestors(inner));
        try {
            if (focused() && caret != anchor) {
                int left = x + backend.textWidth(display(value.substring(0, start())), theme.body);
                int right = x + backend.textWidth(display(value.substring(0, end())), theme.body);
                backend.rect(new Rect(left, y, Math.max(0, right-left), backend.lineHeight(theme.body)), theme.elevated);
            }
            backend.text(text.isEmpty()&&!focused()?placeholder:text, x, y, text.isEmpty()&&!focused()?theme.muted:theme.body);
            if (focused()) backend.rect(new Rect(x + caretX, y, 1, backend.lineHeight(theme.body)), theme.primary);
        } finally { backend.popClip(); }
    }
}
