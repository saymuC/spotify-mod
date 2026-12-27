package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.IOException;
import java.io.InputStream;

/** Guest audio source adapters, tried in order. Room metadata never selects a URL or path for the
 * catalogue/endpoint adapters; the search adapter only turns title/artist into a yt-dlp term. */
interface RoomAudioSource {
    boolean configured();
    Media open(Track track,long position)throws IOException;

    /** Media owns the byte stream; close must be idempotent. */
    interface Media extends AutoCloseable {
        InputStream input();
        long startMs();
        /** Extractors may return several containers; bypass the MP3-only codec. */
        default boolean requiresContainerDecoder(){return false;}
        @Override void close()throws IOException;
    }
}

