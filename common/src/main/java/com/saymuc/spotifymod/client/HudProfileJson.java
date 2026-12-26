package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Versioned, bounded, shareable appearance only. No settings, tokens, paths or account fields. */
final class HudProfileJson {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static final int MAX_BYTES = 32 * 1024;
    static String exportProfile(HudProfile profile) {
        JsonObject root=new JsonObject(); root.addProperty("version",1); root.add("profile",GSON.toJsonTree(profile));
        return GSON.toJson(root);
    }
    static HudProfile importProfile(String json) {
        if(json==null || json.length()>MAX_BYTES || json.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)
            throw new IllegalArgumentException("JSON muito grande.");
        try {
            JsonObject root=JsonParser.parseString(json).getAsJsonObject();
            if(root.get("version")==null || !root.get("version").isJsonPrimitive()
                    || !root.get("version").getAsJsonPrimitive().isNumber() || root.get("version").getAsDouble()!=1)
                throw new IllegalArgumentException("Versão de perfil incompatível.");
            return decodeProfile(root.get("profile")).copyAs(
                    root.getAsJsonObject("profile").get("name").getAsString(),
                    root.getAsJsonObject("profile").get("emoji").getAsString());
        } catch (RuntimeException ex) { throw new IllegalArgumentException("JSON de perfil inválido ou incompatível.",ex); }
    }
    private static HudProfile decodeProfile(JsonElement element) {
        if(element==null || !element.isJsonObject()) throw new IllegalArgumentException("Perfil ausente");
        JsonObject obj=element.getAsJsonObject();
        for(String field:new String[]{"name","emoji","format","palette"}) {
            var v=obj.get(field); if(v==null|| !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isString()) throw new IllegalArgumentException(field);
        }
        if(obj.get("scale")==null || !obj.get("scale").isJsonPrimitive()
                || !obj.get("scale").getAsJsonPrimitive().isNumber() || !Double.isFinite(obj.get("scale").getAsDouble()))
            throw new IllegalArgumentException("scale");
        validateAppearance(obj);
        if(obj.has("canvas")&&!obj.get("canvas").isJsonNull()){
            var c=obj.getAsJsonObject("canvas");
            for(String field:new String[]{"width","height"}){
                var v=c.get(field);
                if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber()
                        ||!Double.isFinite(v.getAsDouble())||v.getAsDouble()!=Math.rint(v.getAsDouble())
                        ||v.getAsDouble()<1||v.getAsDouble()>4096)throw new IllegalArgumentException("canvas");
            }
        }
        if(obj.has("savedFormats")&&!obj.get("savedFormats").isJsonNull()) {
            var saved=obj.getAsJsonObject("savedFormats");
            if(saved.size()>PlayerPreferences.Format.values().length-1)throw new IllegalArgumentException("savedFormats");
            for(var entry:saved.entrySet()) {
                PlayerPreferences.Format.valueOf(entry.getKey());
                if(entry.getKey().equals(obj.get("format").getAsString()))throw new IllegalArgumentException("Active duplicate format");
                validateAppearance(entry.getValue().getAsJsonObject());
            }
        }
        PlayerPreferences.Format.valueOf(obj.get("format").getAsString());
        HudProfile.Palette.valueOf(obj.get("palette").getAsString());
        var decoded=GSON.fromJson(obj,HudProfile.class);
        var saved=new java.util.EnumMap<PlayerPreferences.Format,HudProfile.Appearance>(PlayerPreferences.Format.class);
        if(decoded.savedFormats()!=null)decoded.savedFormats().forEach((key,a)->{
            if(key!=null&&a!=null)saved.put(key,new HudProfile.Appearance(boxes(a.elements()),colors(a.colors()),a.hiddenShortcutLabels()));
        });
        var c=decoded.canvas();
        return new HudProfile(decoded.id(),decoded.name(),decoded.emoji(),decoded.format(),decoded.scale(),
                decoded.palette(),boxes(decoded.elements()),colors(decoded.colors()),saved,
                c==null?null:new HudProfile.Canvas(c.width(),c.height()),decoded.hiddenShortcutLabels());
    }
    private static java.util.Map<HudProfile.Element,HudProfile.Box> boxes(java.util.Map<HudProfile.Element,HudProfile.Box> source){
        var result=new java.util.EnumMap<HudProfile.Element,HudProfile.Box>(HudProfile.Element.class);
        if(source!=null)source.forEach((e,b)->{if(e!=null&&b!=null)result.put(e,new HudProfile.Box(b.x(),b.y(),b.w(),b.h(),b.visible(),b.textScale(),b.alignment()));});
        return result;
    }
    private static HudProfile.Colors colors(HudProfile.Colors c){
        return c==null?HudProfile.Colors.DEFAULT:new HudProfile.Colors(c.panelBackground(),c.panelAccent(),c.foregrounds(),c.backgrounds());
    }
    private static void validateAppearance(JsonObject obj) {
        var mapping=obj.get("elements");
        if(mapping==null || !mapping.isJsonObject() || mapping.getAsJsonObject().size()>HudProfile.Element.values().length)
            throw new IllegalArgumentException("elements");
        for(var entry:mapping.getAsJsonObject().entrySet()) {
            HudProfile.Element.valueOf(entry.getKey());
            var box=entry.getValue().getAsJsonObject();
            for(String f:new String[]{"x","y","w","h"}) {
                var v=box.get(f); if(v==null || !v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber() || !Double.isFinite(v.getAsDouble()))
                    throw new IllegalArgumentException(f);
            }
            if(box.has("alignment")&&!box.get("alignment").isJsonNull())HudProfile.Alignment.valueOf(box.get("alignment").getAsString());
            if(box.has("textScale")){
                var v=box.get("textScale");
                if(!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber()||!Double.isFinite(v.getAsDouble())||v.getAsDouble()<=0)
                    throw new IllegalArgumentException("textScale");
            }
            if(box.get("visible")==null || !box.get("visible").isJsonPrimitive() || !box.get("visible").getAsJsonPrimitive().isBoolean())
                throw new IllegalArgumentException("visible");
        }
        if(obj.has("hiddenShortcutLabels")&&!obj.get("hiddenShortcutLabels").isJsonNull()){
            var hidden=obj.getAsJsonArray("hiddenShortcutLabels");
            if(hidden.size()>6)throw new IllegalArgumentException("hiddenShortcutLabels");
            for(var entry:hidden){
                if(!entry.isJsonPrimitive()||!entry.getAsJsonPrimitive().isString()||
                        !HudProfile.Element.valueOf(entry.getAsString()).hasShortcut())throw new IllegalArgumentException("hiddenShortcutLabels");
            }
        }
        // Version 1 originally had no colors. Preserve old profiles; reject malformed new overrides.
        if(obj.has("colors")&&!obj.get("colors").isJsonNull()) {
            var colors=obj.getAsJsonObject("colors");
            for(String field:new String[]{"panelBackground","panelAccent"})
                if(colors.has(field)&&!colors.get(field).isJsonNull()) validateColor(colors.get(field));
            for(String field:new String[]{"foregrounds","backgrounds"})if(colors.has(field)) {
                var map=colors.getAsJsonObject(field);
                if(map.size()>HudProfile.Element.values().length)throw new IllegalArgumentException(field);
                for(var entry:map.entrySet()){HudProfile.Element.valueOf(entry.getKey());validateColor(entry.getValue());}
            }
        }
    }
    private static void validateColor(JsonElement value) {
        if(!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())throw new IllegalArgumentException("color");
        double n=value.getAsDouble();
        if(!Double.isFinite(n)||n!=Math.rint(n)||n<Integer.MIN_VALUE||n>Integer.MAX_VALUE)throw new IllegalArgumentException("color");
    }
    static HudProfiles decodeCollection(JsonElement value, HudProfiles fallback) {
        if(value==null || !value.isJsonObject()) return fallback;
        try {
            JsonObject obj=value.getAsJsonObject(); var items=obj.getAsJsonArray("profiles");
            if(items==null) return fallback;
            var profiles=new ArrayList<HudProfile>();
            for(var item:items) {
                if(profiles.size()>=HudProfiles.MAX_PROFILES) break;
                try { profiles.add(decodeProfile(item)); } catch(RuntimeException ignored) { }
            }
            return profiles.isEmpty()?fallback:new HudProfiles(obj.has("activeId")?obj.get("activeId").getAsString():null,profiles);
        } catch(RuntimeException ex) { return fallback; }
    }
}

