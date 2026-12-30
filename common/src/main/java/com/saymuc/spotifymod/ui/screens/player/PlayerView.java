package com.saymuc.spotifymod.ui.screens.player;

import java.util.*;
import java.util.function.Consumer;

/** Presentation boundary; no Spotify service, transport, file or game dependency. */
public final class PlayerView {
    private PlayerView(){}
    public enum Status { SUCCESS, PARTIAL, FAILED }
    public enum Control { PREVIOUS, PLAY_PAUSE, NEXT, SHUFFLE, VOLUME_DOWN, VOLUME_UP, SEEK }
    public static final class Item {
        public final String id,title,subtitle,cover;
        public final long duration;
        public final boolean playlist;
        public Item(String id,String title,String subtitle,String cover,long duration,boolean playlist){
            this.id=Objects.requireNonNull(id);this.title=Objects.requireNonNull(title);this.subtitle=Objects.requireNonNull(subtitle);
            this.cover=Objects.requireNonNull(cover);this.duration=duration;this.playlist=playlist;
        }
    }
    public static final class Result {
        public final List<Item> items;
        public final Status status;
        public Result(List<Item> rows,Status status){this.items=Collections.unmodifiableList(new ArrayList<>(rows));this.status=Objects.requireNonNull(status);}
    }
    public static final class State {
        public boolean available,premium,party,host,playing,shuffle,lyricsEnabled=true;
        public String title="",artist="",cover="",track="",health="",room="",playlist="",lyricStatus="";
        public long position,duration;
        public int volume;
        public List<String> lyrics=Collections.emptyList();
        public double lyricCursor=-1;
    }
    public interface Actions {
        void search(String query,Consumer<Result> result);
        void library(Consumer<Result> result);
        void playlist(String id,Consumer<Result> result);
        void pick(Item item,Consumer<Boolean> done);
        void playPlaylist(String id,boolean shuffle,Consumer<Boolean> done);
        boolean suggest(String input);
        void control(Control control,long value);
        void login();void rooms();void settings();void close();
    }
}
