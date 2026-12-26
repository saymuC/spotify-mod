package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.IOException;
import java.io.InputStream;

/** Fixed, locally authorized source adapters. Room metadata never chooses their origin. */
interface RoomAudioSource {
    boolean configured();
    Media open(Track track,long position)throws IOException;

    /** Media owns the byte stream; close must be idempotent. */
    interface Media extends AutoCloseable {
        InputStream input();
        long startMs();
        @Override void close()throws IOException;
    }
}
