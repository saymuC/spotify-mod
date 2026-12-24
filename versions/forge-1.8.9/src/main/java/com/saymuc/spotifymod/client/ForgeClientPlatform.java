package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatComponentText;
import java.nio.file.Path;
import java.util.UUID;

final class ForgeClientPlatform extends ClientPlatform {
    private Minecraft mc(){return Minecraft.getMinecraft();}
    Path configDir(){return mc().mcDataDir.toPath().resolve("config");}
    SpotifyService spotify(){return ForgeSpotifyMod.service();}
    void execute(Runnable r){mc().addScheduledTask(r);}
    boolean inWorld(){return mc().theWorld!=null&&mc().thePlayer!=null;}
    UUID playerId(){return mc().thePlayer==null?null:mc().thePlayer.getUniqueID();}
    String playerName(){return mc().thePlayer==null?"Jogador":mc().thePlayer.getName();}
    // Legacy rooms use the existing authenticated relay. Never send unknown plugin packets.
    boolean nativeRooms(){return false;}
    void sendNativeRoom(String json){throw new IllegalStateException("Relay required for legacy rooms");}
    boolean roomScreenOpen(){return mc().currentScreen instanceof LegacyRoomsScreen||mc().currentScreen instanceof LegacyRoomsScreen.People||mc().currentScreen instanceof LegacyRoomsScreen.Invites||mc().currentScreen instanceof LegacyRoomsScreen.RoomConfig;}
    void refreshRooms(){/* The screen reads immutable snapshots when drawn. */}
    void openRooms(Object parent){mc().displayGuiScreen(new LegacyRoomsScreen((GuiScreen)parent));}
    void notice(String msg){if(mc().thePlayer!=null)mc().thePlayer.addChatMessage(new ChatComponentText("[Spotify] "+msg));}
    boolean hasCover(String key){return ForgeCovers.has(key);}
    void putCover(String key,byte[] data){ForgeCovers.put(key,data);}
}
