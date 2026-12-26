package com.saymuc.spotifymod.client;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.EnumSet;
import java.util.UUID;

/** Immutable, renderer-independent profile. Coordinates are relative to the panel, not screen pixels. */
record HudProfile(String id, String name, String emoji, PlayerPreferences.Format format, double scale,
                  Palette palette, Map<Element, Box> elements, Colors colors,
                  Map<PlayerPreferences.Format, Appearance> savedFormats, Canvas canvas, Set<Element> hiddenShortcutLabels) {
    HudProfile(String id, String name, String emoji, PlayerPreferences.Format format, double scale, Palette palette, Map<Element,Box> elements) {
        this(id,name,emoji,format,scale,palette,elements,Colors.DEFAULT,Map.of(),Canvas.DEFAULT,Set.of());
    }
    record Canvas(int width,int height) {
        static final Canvas DEFAULT=new Canvas(184,99);
        Canvas {width=Math.max(96,Math.min(320,width));height=Math.max(52,Math.min(240,height));}
    }
    record Appearance(Map<Element,Box> elements, Colors colors, Set<Element> hiddenShortcutLabels) {
        Appearance {
            elements=immutableBoxes(elements);
            if(colors==null)colors=Colors.DEFAULT;
            hiddenShortcutLabels=shortcutSet(hiddenShortcutLabels);
        }
    }
    private static Map<Element,Box> immutableBoxes(Map<Element,Box> elements) {
        var safe=new EnumMap<Element,Box>(Element.class);
        if(elements!=null)elements.forEach((e,b)->{if(e!=null&&b!=null)safe.put(e,b);});
        return Map.copyOf(safe);
    }
    static final double MIN_SCALE = .6, MAX_SCALE = 1.55;
    enum Element {
        COVER("Capa"), TITLE("Título"), ARTIST("Artista"), PREVIOUS("Anterior"), PLAY("Play / pausa"),
        NEXT("Próxima"), VOLUME_DOWN("Volume -"), VOLUME_UP("Volume +"), LYRICS_BUTTON("Botão letras"),
        LYRICS("Letra / volume"), PROGRESS("Progresso"), INDICATOR("Barras animadas");
        final String label;
        Element(String label) { this.label = label; }
        boolean hasText(){return this==TITLE||this==ARTIST||this==LYRICS||this==PROGRESS||hasShortcut();}
        boolean hasShortcut(){return switch(this){case PREVIOUS,PLAY,NEXT,VOLUME_DOWN,VOLUME_UP,LYRICS_BUTTON->true;default->false;};}
    }
    enum Palette {
        MINT("Menta", 0xEC141A20, 0xFF283139, 0xFF65D6A4, 0xFFF5F7F8, 0xFFBCC8CC),
        VIOLET("Violeta", 0xEC21182E, 0xFF392C4A, 0xFFD2A6FF, 0xFFF8F1FF, 0xFFD6C9E4),
        OCEAN("Oceano", 0xEC122438, 0xFF263D53, 0xFF77D8FF, 0xFFF1FAFF, 0xFFBFD6E6),
        AMBER("Âmbar", 0xEC2B2118, 0xFF493829, 0xFFFFC173, 0xFFFFF6EA, 0xFFE0CEBA),
        MONO("Monocromático", 0xEC181818, 0xFF343434, 0xFFE5E5E5, 0xFFFFFFFF, 0xFFBDBDBD),
        ROSE("Rosa", 0xEC2F1724, 0xFF4C2C3C, 0xFFFF9FC8, 0xFFFFF2F8, 0xFFE5BBD0);
        final String label; final int background, surface, accent, text, muted;
        Palette(String label, int background, int surface, int accent, int text, int muted) {
            this.label=label; this.background=background; this.surface=surface; this.accent=accent; this.text=text; this.muted=muted;
        }
        Palette next() { return values()[(ordinal()+1)%values().length]; }
    }
    /** Null element denotes panel background/accent. RGB overrides are independent of presets. */
    record Colors(Integer panelBackground, Integer panelAccent, Map<Element,Integer> foregrounds, Map<Element,Integer> backgrounds) {
        static final Colors DEFAULT = new Colors(null,null,Map.of(),Map.of());
        Colors {
            foregrounds = safe(foregrounds,false); backgrounds = safe(backgrounds,true);
        }
        private static Map<Element,Integer> safe(Map<Element,Integer> input,boolean background) {
            var result=new EnumMap<Element,Integer>(Element.class);
            if(input!=null) input.forEach((e,c)->{if(e!=null&&c!=null)result.put(e,background&&c==0?0:c|0xFF000000);});
            return Map.copyOf(result);
        }
        Integer override(Element element,boolean background) {
            return element==null?(background?panelBackground:panelAccent):(background?backgrounds:foregrounds).get(element);
        }
        Colors with(Element element,boolean background,Integer color) {
            if(color!=null && !(background&&color==0)) color=color|0xFF000000;
            if(element==null)return new Colors(background?color:panelBackground,background?panelAccent:color,foregrounds,backgrounds);
            var copy=new EnumMap<Element,Integer>(Element.class);
            copy.putAll(background?backgrounds:foregrounds);
            if(color==null)copy.remove(element);else copy.put(element,color);
            return new Colors(panelBackground,panelAccent,background?foregrounds:copy,background?copy:backgrounds);
        }
        int resolve(Element e,boolean background,int fallback) {
            Integer value=override(e,background);return value==null?fallback:background&&value==0?0:value|0xFF000000;
        }
        static Integer parse(String value) {
            if(value==null||!value.matches("#?[0-9a-fA-F]{6}"))return null;
            return 0xFF000000|Integer.parseInt(value.replace("#",""),16);
        }
        static String hex(int color) { return String.format(java.util.Locale.ROOT,"#%06X",color&0xFFFFFF); }
    }
    enum Alignment {
        DEFAULT("Padrão"), LEFT("Esquerda"), CENTER("Centro"), RIGHT("Direita");
        final String label;
        Alignment(String label){this.label=label;}
        Alignment next(){return values()[(ordinal()+1)%values().length];}
        Alignment resolve(boolean centered){return this==DEFAULT?(centered?CENTER:LEFT):this;}
        float offset(float available,float measured){return switch(this){case CENTER->Math.max(0,(available-measured)/2);case RIGHT->Math.max(0,available-measured);default->0;};}
    }
    record Box(double x, double y, double w, double h, boolean visible, double textScale, Alignment alignment) {
        static final double MIN_TEXT_SCALE=.5, MAX_TEXT_SCALE=2;
        Box(double x,double y,double w,double h,boolean visible){this(x,y,w,h,visible,1,Alignment.DEFAULT);}
        Box(double x,double y,double w,double h,boolean visible,double textScale){this(x,y,w,h,visible,textScale,Alignment.DEFAULT);}
        Box {
            w = bounded(w, .06, 1, .2); h = bounded(h, .045, 1, .1);
            x = bounded(x, 0, 1-w, 0); y = bounded(y, 0, 1-h, 0);
            textScale=bounded(textScale>0?textScale:1,MIN_TEXT_SCALE,MAX_TEXT_SCALE,1);
            if(alignment==null)alignment=Alignment.DEFAULT;
        }
        Box move(double x,double y) { return new Box(x,y,w,h,visible,textScale,alignment); }
        Box resize(double w,double h) { return new Box(x,y,Math.min(w,1-x),Math.min(h,1-y),visible,textScale,alignment); }
        Box withTextScale(double value){return new Box(x,y,w,h,visible,value,alignment);}
        Box withAlignment(Alignment value){return new Box(x,y,w,h,visible,textScale,value);}
        Box shown(boolean value) { return new Box(x,y,w,h,value,textScale,alignment); }
    }
    HudProfile {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) id = UUID.randomUUID().toString();
        name = clean(name, "Perfil", 40);
        emoji = clean(emoji, "♪", 8);
        if (format == null) format = PlayerPreferences.Format.COMPACT;
        scale = bounded(scale, MIN_SCALE, MAX_SCALE, .8);
        if (palette == null) palette = Palette.MINT;
        elements=immutableBoxes(elements);
        if(colors==null) colors=Colors.DEFAULT;
        var saved=new EnumMap<PlayerPreferences.Format,Appearance>(PlayerPreferences.Format.class);
        if(savedFormats!=null)savedFormats.forEach((k,v)->{if(k!=null&&v!=null)saved.put(k,v);});
        saved.remove(format);
        savedFormats=Map.copyOf(saved);
        if(canvas==null)canvas=Canvas.DEFAULT;
        hiddenShortcutLabels=shortcutSet(hiddenShortcutLabels);
    }
    static HudProfile defaults(PlayerPreferences.Format format, double scale) {
        return new HudProfile("default","Padrão","♪",format,scale,Palette.MINT,Map.of());
    }
    static String clean(String value,String fallback,int limit) {
        if(value==null) return fallback;
        String s=value.codePoints().filter(c -> !Character.isISOControl(c)).limit(limit)
                .collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString().strip();
        return s.isEmpty()?fallback:s;
    }
    static double bounded(double v,double min,double max,double fallback) {
        return Double.isFinite(v)?Math.max(min,Math.min(max,v)):fallback;
    }
    HudProfile copyAs(String name,String emoji) { return new HudProfile(UUID.randomUUID().toString(),name,emoji,format,scale,palette,elements,colors,savedFormats,canvas,hiddenShortcutLabels); }
    HudProfile rename(String name,String emoji) { return new HudProfile(id,name,emoji,format,scale,palette,elements,colors,savedFormats,canvas,hiddenShortcutLabels); }
    HudProfile withScale(double value) { return new HudProfile(id,name,emoji,format,value,palette,elements,colors,savedFormats,canvas,hiddenShortcutLabels); }
    HudProfile withFormat(PlayerPreferences.Format value,double scale) {
        if(value==null||value==format)return withScale(scale);
        var saved=new EnumMap<PlayerPreferences.Format,Appearance>(PlayerPreferences.Format.class);
        saved.putAll(savedFormats);
        if(!elements.isEmpty()||!colors.equals(Colors.DEFAULT)||!hiddenShortcutLabels.isEmpty())saved.put(format,new Appearance(elements,colors,hiddenShortcutLabels));
        var next=saved.remove(value);
        return new HudProfile(id,name,emoji,value,scale,palette,next==null?Map.of():next.elements(),
                next==null?Colors.DEFAULT:next.colors(),saved,canvas,next==null?Set.of():next.hiddenShortcutLabels());
    }
    HudProfile withPalette(Palette value) { return new HudProfile(id,name,emoji,format,scale,value,elements,colors,savedFormats,canvas,hiddenShortcutLabels); }
    HudProfile withBox(Element e,Box box) {
        EnumMap<Element,Box> copy = new EnumMap<>(Element.class); copy.putAll(elements); copy.put(e,box);
        return new HudProfile(id,name,emoji,format,scale,palette,copy,colors,savedFormats,canvas,hiddenShortcutLabels);
    }
    HudProfile withColor(Element e,boolean background,Integer color) { return new HudProfile(id,name,emoji,format,scale,palette,elements,colors.with(e,background,color),savedFormats,canvas,hiddenShortcutLabels); }
    private static Set<Element> shortcutSet(Set<Element> input){
        var result=EnumSet.noneOf(Element.class);
        if(input!=null)for(var e:input)if(e!=null&&e.hasShortcut())result.add(e);
        return Set.copyOf(result);
    }
    boolean shortcutLabel(Element element){return element!=null&&element.hasShortcut()&&!hiddenShortcutLabels.contains(element);}
    HudProfile withShortcutLabel(Element element,boolean shown){
        if(element==null||!element.hasShortcut())return this;
        var hidden=EnumSet.noneOf(Element.class);hidden.addAll(hiddenShortcutLabels);
        if(shown)hidden.remove(element);else hidden.add(element);
        return new HudProfile(id,name,emoji,format,scale,palette,elements,colors,savedFormats,canvas,hidden);
    }
    static HudProfile custom(String name){return defaults(PlayerPreferences.Format.CUSTOM,1).copyAs(name,"◆");}
    HudProfile withCanvas(int w,int h){return new HudProfile(id,name,emoji,format,scale,palette,elements,colors,savedFormats,new Canvas(w,h),hiddenShortcutLabels);}
    HudProfile resetLayout() { return new HudProfile(id,name,emoji,format,scale,palette,Map.of(),colors,savedFormats,canvas,hiddenShortcutLabels); }
}

