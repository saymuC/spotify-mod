package com.saymuc.spotifymod.client;

import java.util.EnumMap;
import java.util.Map;
import static com.saymuc.spotifymod.client.HudProfile.Element;

/** Shared drawing, editor and input geometry. All positions are bounded by the same panel. */
final class PanelLayout {
    static final int MARGIN=4;
    static final int HEADER=13;
    enum Action { NONE, DRAG, RESIZE, EDIT, PREVIOUS, TOGGLE, NEXT, VOLUME_DOWN, VOLUME_UP, LYRICS, SEEK }
    record Rect(int x,int y,int w,int h) {
        boolean contains(double px,double py) { return px>=x && px<x+w && py>=y && py<y+h; }
    }
    static final Element[] CONTROLS={Element.PREVIOUS,Element.PLAY,Element.NEXT,Element.VOLUME_DOWN,Element.VOLUME_UP,Element.LYRICS_BUTTON};
    private static final Action[] CONTROL_ACTIONS={Action.PREVIOUS,Action.TOGGLE,Action.NEXT,Action.VOLUME_DOWN,Action.VOLUME_UP,Action.LYRICS};
    record Template(int width,int height,boolean simple,Map<Element,Rect> boxes,Map<Element,HudProfile.Box> specs) {
        Rect rect(Element e) { return boxes.get(e); }
        boolean visible(Element e) { return specs.get(e).visible(); }
        Rect control(int index) { return rect(CONTROLS[index]); }
        Rect progress() {
            var b=rect(Element.PROGRESS); if(simple)return new Rect(b.x,b.y+Math.max(0,(b.h-4)/2),b.w,Math.min(4,b.h));
            int inset=Math.min(26, Math.max(0,(b.w-12)/3));
            return new Rect(b.x+inset,b.y+Math.max(0,(b.h-5)/2),Math.max(1,b.w-2*inset),Math.min(5,b.h));
        }
        Rect edit() { return new Rect(width-24,1,20,11); }
        Action action(double x,double y) {
            if(!new Rect(0,0,width,height).contains(x,y)) return Action.NONE;
            if(y<HEADER) return Action.DRAG;
            Element hit=elementAt(x,y);
            // Match drawing order: an element placed over a control must not click through.
            for(int i=0;i<CONTROLS.length;i++) if(hit==CONTROLS[i]) return CONTROL_ACTIONS[i];
            if(hit==Element.PROGRESS&&progress().contains(x,y)) return Action.SEEK;
            return Action.NONE;
        }
        Element elementAt(double x,double y) {
            var es=Element.values();
            for(int i=es.length-1;i>=0;i--) if(visible(es[i])&&rect(es[i]).contains(x,y)) return es[i];
            return null;
        }
        HudProfile.Box box(Element e) { return specs.get(e); }
    }
    private static Template build(HudProfile p) {
        int w,h,cx,cy,cw,controlsX,controlsY,controlW,tx,ty,ay,ly;
        switch(p.format()) {
            case SIMPLE -> {w=192;h=67;cx=5;cy=16;cw=32;controlsX=46;controlsY=44;controlW=23;tx=44;ty=16;ay=43;ly=46;}
            case WIDE -> {w=242;h=103;cx=8;cy=16;cw=48;controlsX=64;controlsY=44;controlW=28;tx=64;ty=17;ay=29;ly=69;}
            case CARD -> {w=158;h=204;cx=33;cy=16;cw=92;controlsX=8;controlsY=139;controlW=23;tx=8;ty=112;ay=124;ly=164;}
            default -> {w=184;h=99;cx=8;cy=16;cw=34;controlsX=48;controlsY=41;controlW=21;tx=48;ty=16;ay=28;ly=65;}
        }
        var defaults=new EnumMap<Element,Rect>(Element.class);
        defaults.put(Element.COVER,new Rect(cx,cy,cw,cw));
        defaults.put(Element.TITLE,new Rect(tx,ty,w-tx-7,11));
        defaults.put(Element.ARTIST,new Rect(tx,ay,w-tx-7,11));
        for(int i=0;i<CONTROLS.length;i++) defaults.put(CONTROLS[i],new Rect(controlsX+i*controlW,controlsY,controlW-1,22));
        defaults.put(Element.LYRICS,new Rect(8,ly,w-16,20));
        boolean custom=p.format()==PlayerPreferences.Format.CUSTOM, simple=p.format()==PlayerPreferences.Format.SIMPLE;
        defaults.put(Element.PROGRESS,simple?new Rect(44,33,123,9):new Rect(8,h-13,w-16,11));
        defaults.put(Element.INDICATOR,simple?new Rect(173,28,15,15):new Rect(w-25,16,17,15));
        int baseW=w,baseH=h;
        if(custom){w=p.canvas().width();h=p.canvas().height();}
        var specs=new EnumMap<Element,HudProfile.Box>(Element.class);
        var boxes=new EnumMap<Element,Rect>(Element.class);
        for(var e:Element.values()) {
            var d=defaults.get(e);
            // Element coordinates exclude the header, which remains available to drag/edit.
            var b=p.elements().getOrDefault(e,new HudProfile.Box((double)d.x/baseW,(double)(d.y-HEADER)/(baseH-HEADER),
                    (double)d.w/baseW,(double)d.h/(baseH-HEADER),!custom&&(simple
                    ? e==Element.COVER||e==Element.TITLE||e==Element.PROGRESS||e==Element.INDICATOR
                    : e!=Element.INDICATOR)));
            specs.put(e,b);
            int x=(int)Math.round(b.x()*w), y=HEADER+(int)Math.round(b.y()*(h-HEADER));
            boxes.put(e,new Rect(x,y,Math.max(1,Math.min(w-x,(int)Math.round(b.w()*w))),Math.max(1,Math.min(h-y,(int)Math.round(b.h()*(h-HEADER))))));
        }
        return new Template(w,h,simple||custom,Map.copyOf(boxes),Map.copyOf(specs));
    }
    // Immutable profiles: cache geometry across frames, never rebuild on song ticks.
    private static final Template[] PRESETS=java.util.Arrays.stream(PlayerPreferences.Format.values())
            .map(f->build(HudProfile.defaults(f,1))).toArray(Template[]::new);
    private static HudProfile cachedProfile;
    private static Template cachedTemplate;
    static synchronized Template template(HudProfile p) {
        if(p.elements().isEmpty()&&(p.format()!=PlayerPreferences.Format.CUSTOM||p.canvas().equals(HudProfile.Canvas.DEFAULT))) return PRESETS[p.format().ordinal()];
        if(cachedProfile==null||p.format()!=cachedProfile.format()||!p.canvas().equals(cachedProfile.canvas())||!p.elements().equals(cachedProfile.elements())) {
            cachedTemplate=build(p); cachedProfile=p;
        }
        return cachedTemplate;
    }
    static Template template(PlayerPreferences.Format f) { return PRESETS[f.ordinal()]; }

    /** Text size is per format and element. Grow the normalized box around its anchor,
     * bounded by the panel; long strings still wrap/page or fit inside the resulting box. */
    static HudProfile resizeText(HudProfile profile,Element element,double delta){
        if(element==null||!element.hasText())return profile;
        var old=template(profile).box(element);
        double next=HudProfile.bounded(old.textScale()+delta,HudProfile.Box.MIN_TEXT_SCALE,HudProfile.Box.MAX_TEXT_SCALE,1);
        if(Math.abs(next-old.textScale())<.000001)return profile;
        double ratio=next/old.textScale();
        double w=Math.max(.06,Math.min(1,old.w()*ratio)),h=Math.max(.045,Math.min(1,old.h()*ratio));
        var box=new HudProfile.Box(old.x(),old.y(),w,h,old.visible(),next,old.alignment());
        return profile.withBox(element,fitBox(profile,element,box));
    }
    /** New elements seek the nearest free slot; existing hidden elements retain saved coordinates. */
    static HudProfile.Box showBox(HudProfile profile,Element element) {
        var t=template(profile);var b=t.box(element).shown(true);
        if(profile.format()!=PlayerPreferences.Format.CUSTOM||profile.elements().containsKey(element))return b;
        return fitBox(profile,element,b);
    }
    /** Keep free placement when space exists, otherwise choose the nearest available position. */
    static HudProfile.Box fitBox(HudProfile profile,Element element,HudProfile.Box b){
        if(profile.format()!=PlayerPreferences.Format.CUSTOM)return b;
        var t=template(profile);
        if(free(t,element,b))return b;
        HudProfile.Box best=null;double distance=Double.POSITIVE_INFINITY;
        for(int y=0;y<=20;y++)for(int x=0;x<=20;x++){
            var candidate=b.move(x*(1-b.w())/20,y*(1-b.h())/20);
            double d=Math.pow(candidate.x()-b.x(),2)+Math.pow(candidate.y()-b.y(),2);
            if(d<distance&&free(t,element,candidate)){best=candidate;distance=d;}
        }
        return best==null?b:best;
    }
    private static boolean free(Template t,Element e,HudProfile.Box b){
        for(var other:Element.values())if(other!=e&&t.visible(other)){
            var a=t.box(other);
            double gapX=1.0/t.width(),gapY=1.0/(t.height()-HEADER);
            if(b.x()<a.x()+a.w()+gapX&&b.x()+b.w()+gapX>a.x()&&b.y()<a.y()+a.h()+gapY&&b.y()+b.h()+gapY>a.y())return false;
        }
        return true;
    }

    record Placement(Template template,double x,double y,double scale,double travelX,double travelY,double marginX,double marginY) {
        boolean contains(double px,double py) { return px>=x && px<x+template.width*scale && py>=y && py<y+template.height*scale; }
        double localX(double px){return (px-x)/scale;}
        double localY(double py){return (py-y)/scale;}
        Action action(double px,double py){return template.action(localX(px),localY(py));}
        PlayerPreferences.Position positionAt(double left,double top,PlayerPreferences.Position fallback) {
            return new PlayerPreferences.Position(travelX>0?(left-marginX)/travelX:fallback.x(),travelY>0?(top-marginY)/travelY:fallback.y());
        }
        double seekFraction(double px){var bar=template.progress();return Math.max(0,Math.min(1,(localX(px)-bar.x)/bar.w));}
        boolean onResizeEdge(double px,double py) {
            if(!contains(px,py)) return false;
            double lx=localX(px),ly=localY(py);
            return lx<3 || lx>=template.width-3 || ly>=template.height-3;
        }
    }
    static Placement place(PlayerPreferences.Format format,PlayerPreferences.Size size,PlayerPreferences.Position pos,int width,int height) {
        return place(template(format),size.scale,pos,width,height);
    }
    static Placement place(HudProfile p,PlayerPreferences.Position pos,int width,int height) {
        return place(template(p),p.scale(),pos,width,height);
    }
    static Placement place(Template t,double desired,PlayerPreferences.Position pos,int width,int height) {
        double mx=Math.min(MARGIN,Math.max(0,(width-1)/2.0)),my=Math.min(MARGIN,Math.max(0,(height-1)/2.0));
        double ax=Math.max(1,width-2*mx),ay=Math.max(1,height-2*my);
        double scale=Math.min(desired,Math.min(ax/t.width,ay/t.height));
        double tx=Math.max(0,ax-t.width*scale),ty=Math.max(0,ay-t.height*scale);
        return new Placement(t,mx+pos.x()*tx,my+pos.y()*ty,scale,tx,ty,mx,my);
    }
}

