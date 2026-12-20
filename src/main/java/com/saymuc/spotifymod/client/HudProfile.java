package com.saymuc.spotifymod.client;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/** Immutable, renderer-independent profile. Coordinates are relative to the panel, not screen pixels. */
record HudProfile(String id, String name, String emoji, PlayerPreferences.Format format, double scale,
                  Palette palette, Map<Element, Box> elements) {
    static final double MIN_SCALE = .6, MAX_SCALE = 1.55;
    enum Element {
        COVER("Capa"), TITLE("Título"), ARTIST("Artista"), PREVIOUS("Anterior"), PLAY("Play / pausa"),
        NEXT("Próxima"), VOLUME_DOWN("Volume -"), VOLUME_UP("Volume +"), LYRICS_BUTTON("Botão letras"),
        LYRICS("Letra / volume"), PROGRESS("Progresso");
        final String label;
        Element(String label) { this.label = label; }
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
    record Box(double x, double y, double w, double h, boolean visible) {
        Box {
            w = bounded(w, .06, 1, .2); h = bounded(h, .045, 1, .1);
            x = bounded(x, 0, 1-w, 0); y = bounded(y, 0, 1-h, 0);
        }
        Box move(double x,double y) { return new Box(x,y,w,h,visible); }
        Box resize(double w,double h) { return new Box(x,y,Math.min(w,1-x),Math.min(h,1-y),visible); }
        Box shown(boolean value) { return new Box(x,y,w,h,value); }
    }
    HudProfile {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,64}")) id = UUID.randomUUID().toString();
        name = clean(name, "Perfil", 40);
        emoji = clean(emoji, "♪", 8);
        if (format == null) format = PlayerPreferences.Format.COMPACT;
        scale = bounded(scale, MIN_SCALE, MAX_SCALE, .8);
        if (palette == null) palette = Palette.MINT;
        EnumMap<Element,Box> safe = new EnumMap<>(Element.class);
        if (elements != null) elements.forEach((k,v)->{if(k!=null && v!=null) safe.put(k,v);});
        elements = Map.copyOf(safe);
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
    HudProfile copyAs(String name,String emoji) { return new HudProfile(UUID.randomUUID().toString(),name,emoji,format,scale,palette,elements); }
    HudProfile rename(String name,String emoji) { return new HudProfile(id,name,emoji,format,scale,palette,elements); }
    HudProfile withScale(double value) { return new HudProfile(id,name,emoji,format,value,palette,elements); }
    HudProfile withFormat(PlayerPreferences.Format value,double scale) {
        return new HudProfile(id,name,emoji,value,scale,palette,value==format?elements:Map.of());
    }
    HudProfile withPalette(Palette value) { return new HudProfile(id,name,emoji,format,scale,value,elements); }
    HudProfile withBox(Element e,Box box) {
        EnumMap<Element,Box> copy = new EnumMap<>(Element.class); copy.putAll(elements); copy.put(e,box);
        return new HudProfile(id,name,emoji,format,scale,palette,copy);
    }
    HudProfile resetLayout() { return new HudProfile(id,name,emoji,format,scale,palette,Map.of()); }
}
