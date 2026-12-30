package com.saymuc.spotifymod.ui.screens.hud;

import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import java.util.*;

public final class HudElementView {
    private HudElementView(){}
    public enum Action { VISIBILITY, FOREGROUND, BACKGROUND, CLEAR_FOREGROUND, CLEAR_BACKGROUND, TRANSPARENT,
        ALIGN, TEXT_SIZE, SHORTCUT, MOVE_X, MOVE_Y, WIDTH, HEIGHT, CANVAS_WIDTH, CANVAS_HEIGHT,
        POSITION_X, POSITION_Y, CLASSIC, CLOSE }
    public static final class Element {
        public String id="",name="",foreground="",background="",alignment="";
        public boolean visible,text,shortcut,shortcutShown,transparent;
        public double x,y,w,h,textScale;
    }
    public static final class State {
        public List<Element> elements=Collections.emptyList();
        public boolean custom;
        public Element panel=new Element();
        public int canvasWidth,canvasHeight;
        public double positionX,positionY;
    }
    public interface Actions {
        State state();
        String perform(String id,Action action,String value,double delta);
        void preview(UiRenderBackend backend,Rect area,String selected);
        /** Return selected element, or empty string for the panel. Null means no hit. */
        String begin(Rect area,double x,double y);
        void drag(double x,double y);
        void end(double x,double y);
        void cancel();
    }
}
