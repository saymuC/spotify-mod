package com.saymuc.spotifymod.client;

import java.util.List;
import java.util.function.Consumer;

/** Keeps only one upcoming track in the native queue. Each append emits a Connect state PUT. */
final class PlaylistWindow {
    private final List<String> plan;
    private int current, queued=-1;
    private boolean firstSeen, active=true;
    PlaylistWindow(List<String> plan){this.plan=List.copyOf(plan);if(plan.isEmpty())throw new IllegalArgumentException("Playlist vazia");}
    String current(){return plan.get(current);}
    String upcoming(){return active&&current+1<plan.size()?plan.get(current+1):"";}
    boolean active(){return active;}
    void appendNext(Consumer<String> append) {
        if(!active||current+1>=plan.size()||queued==current+1)return;
        append.accept(plan.get(current+1));queued=current+1;
    }
    void observed(String uri,Consumer<String> append) {
        if(!active)return;
        if(!firstSeen&&current().equals(uri)){firstSeen=true;appendNext(append);return;}
        if(current+1<plan.size()&&plan.get(current+1).equals(uri)){
            current++;firstSeen=true;appendNext(append);
        } else if(!current().equals(uri))active=false; // external context or prior track
    }
    void reload(Consumer<String> append){queued=-1;firstSeen=false;appendNext(append);}
}
