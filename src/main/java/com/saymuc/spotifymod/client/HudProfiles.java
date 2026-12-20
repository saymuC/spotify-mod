package com.saymuc.spotifymod.client;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Small bounded profile collection; imported profiles never overwrite an existing id. */
record HudProfiles(String activeId, List<HudProfile> profiles) {
    static final int MAX_PROFILES = 24;
    HudProfiles {
        var unique = new LinkedHashMap<String,HudProfile>();
        if(profiles!=null) for(var p:profiles) if(p!=null && unique.size()<MAX_PROFILES) unique.putIfAbsent(p.id(),p);
        if(unique.isEmpty()) { var p=HudProfile.defaults(PlayerPreferences.Format.COMPACT,.8); unique.put(p.id(),p); }
        profiles=List.copyOf(unique.values());
        if(!unique.containsKey(activeId)) activeId=profiles.getFirst().id();
    }
    static HudProfiles defaults(PlayerPreferences.Format format,double scale) { var p=HudProfile.defaults(format,scale); return new HudProfiles(p.id(),List.of(p)); }
    HudProfile active() { for(var p:profiles) if(p.id().equals(activeId)) return p; return profiles.getFirst(); }
    HudProfiles select(String id) { return profiles.stream().anyMatch(p->p.id().equals(id))?new HudProfiles(id,profiles):this; }
    HudProfiles replace(HudProfile profile) { return new HudProfiles(activeId,profiles.stream().map(p->p.id().equals(profile.id())?profile:p).toList()); }
    HudProfiles add(HudProfile p) {
        if(profiles.size()>=MAX_PROFILES) throw new IllegalStateException("Limite de "+MAX_PROFILES+" perfis.");
        var copy=new ArrayList<>(profiles); var fresh=p.copyAs(p.name(),p.emoji()); copy.add(fresh);
        return new HudProfiles(fresh.id(),copy);
    }
    HudProfiles delete(String id) {
        if(profiles.size()==1 && profiles.getFirst().id().equals(id)) {
            var clean=HudProfile.defaults(PlayerPreferences.Format.COMPACT,.8).copyAs("Padrão","♪");
            return new HudProfiles(clean.id(),List.of(clean));
        }
        return new HudProfiles(activeId,profiles.stream().filter(p->!p.id().equals(id)).toList());
    }
}
