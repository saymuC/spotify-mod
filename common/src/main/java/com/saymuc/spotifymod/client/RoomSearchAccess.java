package com.saymuc.spotifymod.client;

/** Source selection depends only on account entitlement, never on the room catalogue. */
enum RoomSearchAccess {
    SPOTIFY, SUGGESTION, LOCKED;
    static RoomSearchAccess of(boolean premium,boolean member){
        return premium?SPOTIFY:member?SUGGESTION:LOCKED;
    }
}
