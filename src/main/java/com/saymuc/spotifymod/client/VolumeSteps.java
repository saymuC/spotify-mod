package com.saymuc.spotifymod.client;

/** The keyboard, miniplayer and slider use one absolute volume conversion. */
final class VolumeSteps {
    static int clamp(int value) { return Math.max(0,Math.min(100,value)); }
    static int adjust(int current,boolean increase) { return clamp(clamp(current)+(increase?5:-5)); }
    static int raw(int percent,int max) { return (int)Math.round(clamp(percent)*(double)max/100); }
}
