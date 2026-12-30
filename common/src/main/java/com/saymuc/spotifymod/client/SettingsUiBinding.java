package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.screens.settings.SettingsView;
import java.util.function.Consumer;

/** Existing preference methods are the sole source of truth; no configuration format changes. */
final class SettingsUiBinding implements SettingsView.Actions {
    private final PreferencesStore store;
    private final SpotifyService service;
    private final Consumer<SettingsView.Action> navigate;
    SettingsUiBinding(PreferencesStore store,SpotifyService service,Consumer<SettingsView.Action> navigate){
        this.store=store;this.service=service;this.navigate=navigate;
    }
    public SettingsView.State state(){
        var p=store.get();var s=new SettingsView.State();
        s.device=p.deviceName();s.available=service.playerMenusAllowed();s.hud=p.hudEnabled();s.menus=p.screenPlayerEnabled();s.lyrics=p.lyricsEnabled();s.labels=p.shortcutLabelsEnabled();
        s.quality=switch(p.audioQuality()){case NORMAL->"Normal";case HIGH->"Alta";case VERY_HIGH->"Muito alta";};
        s.format=switch(p.format()){case COMPACT->"Compacto";case WIDE->"Faixa";case CARD->"Cartão";case SIMPLE->"Simples";case CUSTOM->p.profile().name();};
        s.size=Math.round(p.profile().scale()*100)+"%";return s;
    }
    public void saveDevice(String value){store.update(p->p.withDevice(value,p.audioQuality()));}
    public void action(SettingsView.Action action){
        switch(action){
            case QUALITY -> store.update(p->p.withDevice(p.deviceName(),next(p.audioQuality(),PlayerPreferences.Quality.values())));
            case HUD -> store.update(p->p.withHud(!p.hudEnabled()));
            case MENUS -> store.update(p->p.withScreenPlayer(!p.screenPlayerEnabled()));
            case LYRICS -> store.update(p->p.withLyrics(!p.lyricsEnabled()));
            case LABELS -> store.update(p->p.withShortcutLabels(!p.shortcutLabelsEnabled()));
            case SIZE -> store.update(p->p.withAppearance(p.format(),next(p.size(),PlayerPreferences.Size.values())));
            default -> navigate.accept(action);
        }
    }
    private static <T extends Enum<T>> T next(T value,T[] values){return values[(value.ordinal()+1)%values.length];}
}
