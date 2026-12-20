package com.saymuc.spotifymod.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** A complete ordered snapshot of playable tracks, independent of Spotify's context resolver. */
final class PlaylistPlayback {
    static List<String> plan(List<String> tracks,boolean shuffle,Random random) {
        var result=new ArrayList<String>();
        for(String uri:tracks) {
            if(uri!=null&&uri.startsWith("spotify:track:")) {
                try {result.add(SpotifyUri.parse(uri));} catch(IllegalArgumentException ignored) {}
            }
        }
        if(result.isEmpty())throw new IllegalArgumentException("Playlist sem faixas reproduzíveis.");
        if(shuffle)Collections.shuffle(result,random);
        return List.copyOf(result);
    }
    /** The first track must be accepted before subsequent items are queued. Duplicates are intentional. */
    static void start(List<String> ordered,Consumer<String> load,Consumer<String> queue) {
        if(ordered.isEmpty())throw new IllegalArgumentException("Playlist vazia.");
        load.accept(ordered.getFirst());
        for(int i=1;i<ordered.size();i++)queue.accept(ordered.get(i));
    }
}
