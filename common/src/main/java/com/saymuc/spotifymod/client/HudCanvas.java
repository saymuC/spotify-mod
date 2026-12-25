package com.saymuc.spotifymod.client;

/** Rendering primitives in logical GUI pixels, implemented by each game version. */
interface HudCanvas {
    void push();
    void pop();
    void translate(float x,float y);
    void scale(float scale);
    void fill(int x,int y,int right,int bottom,int argb);
    void text(String text,int x,int y,int argb);
    void centered(String text,int x,int y,int argb);
    int width(String text);
    int lineHeight();
    Object fontIdentity();
    boolean cover(String uri,int x,int y,int size);
    String keyLabel(String action);
}
