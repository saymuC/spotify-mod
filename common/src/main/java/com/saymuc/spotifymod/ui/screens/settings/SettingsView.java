package com.saymuc.spotifymod.ui.screens.settings;

/** UI preferences projection; persistent schema and mutation remain in the existing store. */
public final class SettingsView {
    private SettingsView(){}
    public enum Action { QUALITY, HUD, MENUS, LYRICS, LABELS, SIZE, FORMAT, STUDIO, POSITION, PROFILES, KEYS, RECONNECT, REPORT, UPDATES, CLOSE }
    public static final class State {
        public String device="",quality="",format="",size="";
        public boolean available,hud,menus,lyrics,labels;
    }
    public interface Actions {
        State state();
        void saveDevice(String value);
        void action(Action action);
    }
}
