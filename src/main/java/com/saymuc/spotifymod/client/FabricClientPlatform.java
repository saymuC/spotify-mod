package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.nio.file.Path;
import java.util.UUID;

final class FabricClientPlatform extends ClientPlatform {
    private Minecraft mc(){return Minecraft.getInstance();}
    @Override Path gameDir(){return FabricLoader.getInstance().getGameDir();}
    @Override Path configDir(){return FabricLoader.getInstance().getConfigDir();}
    @Override SpotifyService spotify(){return SpotifyModClient.spotify();}
    @Override void execute(Runnable task){mc().execute(task);}
    @Override boolean inWorld(){return mc().getConnection()!=null;}
    @Override UUID playerId(){return mc().player==null?null:mc().player.getUUID();}
    @Override String playerName(){return mc().player==null?"Jogador":mc().player.getName().getString();}
    @Override String reportPlatform(){return "FABRIC_1.21.11";}
    @Override String reportVersion(){return FabricLoader.getInstance().getModContainer("spotify-mod").map(m->m.getMetadata().getVersion().getFriendlyString()).orElse("unknown");}
    @Override String roomScope(){
        var data=mc().getCurrentServer();
        if(data!=null)return com.saymuc.spotifymod.party.RelayWire.multiplayerScope(data.ip);
        var server=mc().getSingleplayerServer();
        return server==null?"":com.saymuc.spotifymod.party.RelayWire.scope("local:"+playerId()+":"+server.getWorldData().getLevelName());
    }
    @Override boolean nativeRooms(){return ClientPlayNetworking.canSend(RoomPackets.Request.TYPE);}
    @Override void sendNativeRoom(String json){ClientPlayNetworking.send(new RoomPackets.Request(json));}
    @Override boolean roomScreenOpen(){return mc().screen instanceof MusicRoomsScreen||mc().screen instanceof ClassicMusicRoomsScreen;}
    @Override void refreshRooms(){if(mc().screen instanceof MusicRoomsScreen screen)screen.changed();else if(mc().screen instanceof ClassicMusicRoomsScreen classic)classic.changed();}
    @Override void openRooms(Object parent){mc().setScreen(Boolean.getBoolean("spotify.ui.classicRooms")?new ClassicMusicRoomsScreen((Screen)parent):new MusicRoomsScreen((Screen)parent));}
    @Override void notice(String message){SpotifyModClient.showToast(Component.literal(message));}
    @Override void updateNotice(String message){notice(message);if(mc().player!=null)mc().gui.getChat().addMessage(Component.literal("[Spotify] "+message));}
    @Override boolean hasCover(String key){return CoverTextures.has(key);}
    @Override void retryCover(String key){CoverTextures.retry(key);}
    @Override void putCover(String key,byte[] data){CoverTextures.put(key,data);}
}
