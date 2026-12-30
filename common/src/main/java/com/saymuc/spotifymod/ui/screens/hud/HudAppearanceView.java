package com.saymuc.spotifymod.ui.screens.hud;

import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import java.util.*;

public final class HudAppearanceView {
    private HudAppearanceView(){}
    public enum Format { COMPACT, WIDE, CARD, SIMPLE, CUSTOM }
    public enum Action { SELECT, PRESET, SCALE, PALETTE, RENAME, CREATE, DELETE, COPY, PASTE, EDIT, POSITION, CLOSE }
    public static final class Profile {
        public final String id,name,emoji;
        public Profile(String id,String name,String emoji){this.id=id;this.name=name;this.emoji=emoji;}
    }
    public static final class State {
        public List<Profile> profiles=Collections.emptyList();
        public String selected="",name="",emoji="",palette="";
        public Format format=Format.COMPACT;
        public double scale=.8;
    }
    public interface Actions {
        State state();
        /** Empty result is success. */
        String perform(Action action,String value,String extra,double number);
        /** Pure preview of the current immutable appearance, not a playback action. */
        void preview(UiRenderBackend backend,Rect area);
    }
}
