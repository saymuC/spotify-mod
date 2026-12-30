package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.screens.player.PlayerView;
import java.util.*;
import java.util.function.Consumer;

/** Thin client-thread binding, delegating all playback, cache and auth operations to existing services. */
final class PlayerUiBinding implements PlayerView.Actions {
    private final SpotifyService spotify;
    private final PreferencesStore preferences;
    private final Runnable login,rooms,settings,close;
    private Lyrics lastLyrics;
    private List<String> lines=List.of();
    PlayerUiBinding(SpotifyService spotify,PreferencesStore preferences,Runnable login,Runnable rooms,Runnable settings,Runnable close){
        this.spotify=spotify;this.preferences=preferences;this.login=login;this.rooms=rooms;this.settings=settings;this.close=close;
    }
    PlayerView.State state(){
        var party=PartyClient.get();var playback=spotify.viewState();var lyrics=spotify.lyrics();
        PlayerView.State s=new PlayerView.State();
        s.available=spotify.playerMenusAllowed();s.premium=spotify.hasPremium();s.party=party.active();s.host=party.host();
        s.track=orEmpty(playback.uri());s.title=orEmpty(playback.title());s.artist=orEmpty(playback.artist());s.cover=s.track;s.position=spotify.viewPositionMs();s.duration=playback.durationMs();
        s.playing=playback.playing();s.volume=playback.volume();s.shuffle=spotify.isShuffle();s.playlist=spotify.playingPlaylist();s.lyricsEnabled=preferences.get().lyricsEnabled();
        s.room=s.party?party.room().name():"";s.health=orEmpty(party.localGuest()?party.localAudioLabel():spotify.connectionStatus());
        if(s.health.isBlank()&&playback.buffering())s.health="Carregando…";
        if(lyrics!=lastLyrics){lastLyrics=lyrics;lines=lyrics.lines().stream().map(Lyrics.Line::text).toList();}
        if(Objects.equals(lyrics.uri(),s.track)){s.lyrics=lines;s.lyricCursor=lyrics.cursorAt(s.position);}
        s.lyricStatus=lyrics.searching()?"Carregando letras…":lyrics.failed()?"Falha ao carregar letras.":"Sem letras sincronizadas.";
        return s;
    }
    private static PlayerView.Result result(LookupResult<SearchItem> result){
        List<PlayerView.Item> items=new ArrayList<>();
        for(SearchItem i:result.items())items.add(new PlayerView.Item(i.uri(),orEmpty(i.title()),orEmpty(i.subtitle()),orEmpty(i.imageUrl()),i.durationMs(),i.uri().startsWith("spotify:playlist:")));
        return new PlayerView.Result(items,PlayerView.Status.valueOf(result.status().name()));
    }
    private static String orEmpty(String s){return s==null?"":s;}
    public void search(String query,Consumer<PlayerView.Result> done){spotify.search(query,r->done.accept(result(r)));}
    public void library(Consumer<PlayerView.Result> done){spotify.library(r->done.accept(result(r)));}
    public void playlist(String id,Consumer<PlayerView.Result> done){spotify.playlistTracks(id,r->done.accept(result(r)));}
    public void pick(PlayerView.Item item,Consumer<Boolean> done){
        if(PartyClient.get().add(new SearchItem(item.id,item.title,item.subtitle,item.cover,item.duration))){done.accept(true);return;}
        spotify.play(item.id,ex->done.accept(ex==null));
    }
    public void playPlaylist(String id,boolean shuffle,Consumer<Boolean> done){spotify.playPlaylist(id,shuffle,e->done.accept(e==null));}
    public boolean suggest(String input){return PartyClient.get().suggest(input);}
    public void control(PlayerView.Control control,long value){
        if(!spotify.playerMenusAllowed())return;
        var party=PartyClient.get();
        switch(control){
            case VOLUME_DOWN -> spotify.adjustVolume(false);
            case VOLUME_UP -> spotify.adjustVolume(true);
            case SHUFFLE -> {if(spotify.hasPremium()&&!party.active())spotify.toggleShuffle(null);}
            default -> {
                if(party.active()&&!party.host())return;
                switch(control){
                    case PREVIOUS -> spotify.previous();
                    case PLAY_PAUSE -> spotify.togglePlayback();
                    case NEXT -> spotify.next();
                    case SEEK -> spotify.seek(Math.max(0,Math.min(value,spotify.viewState().durationMs())));
                    default -> {}
                }
            }
        }
    }
    void prepareCovers(List<String> keys){String current=spotify.viewState().uri();for(String key:keys)if(!key.equals(current))spotify.loadImage(key);}
    public void login(){login.run();}
    public void rooms(){rooms.run();}
    public void settings(){settings.run();}
    public void close(){close.run();}
}
