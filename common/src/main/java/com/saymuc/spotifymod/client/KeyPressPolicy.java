package com.saymuc.spotifymod.client;

/** Consumes click queues even in menus; held keys do not repeatedly skip/toggle the player. */
final class KeyPressPolicy {
    private boolean wasDown;
    int presses(int clicks, boolean down, boolean gameplay) {
        int result = gameplay && !wasDown ? Math.min(Math.max(clicks, 0), 2) : 0;
        wasDown = down;
        return result;
    }
    void reset() { wasDown = false; }
}
