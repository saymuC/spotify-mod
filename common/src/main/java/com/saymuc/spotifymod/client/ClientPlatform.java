package com.saymuc.spotifymod.client;

import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;

/** The only client/game boundary used by playback and room coordination. */
abstract class ClientPlatform {
    private static volatile ClientPlatform current;
    static void install(ClientPlatform platform) { current=Objects.requireNonNull(platform); }
    static ClientPlatform get() {
        if(current==null) throw new IllegalStateException("Client platform has not been initialized");
        return current;
    }
    abstract Path configDir();
    Path gameDir(){return configDir().getParent();}
    abstract SpotifyService spotify();
    abstract void execute(Runnable task);
    abstract boolean inWorld();
    abstract UUID playerId();
    abstract String playerName();
    abstract String reportPlatform();
    abstract String reportVersion();
    abstract String roomScope();
    abstract boolean nativeRooms();
    abstract void sendNativeRoom(String json);
    abstract boolean roomScreenOpen();
    abstract void refreshRooms();
    abstract void openRooms(Object parent);
    abstract void notice(String message);
    void updateNotice(String message){notice(message);}
    abstract boolean hasCover(String key);
    void retryCover(String key){}
    abstract void putCover(String key,byte[] data);
}

