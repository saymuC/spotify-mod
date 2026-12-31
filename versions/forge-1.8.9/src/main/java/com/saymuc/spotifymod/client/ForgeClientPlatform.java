package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.ChatComponentText;
import java.nio.file.Path;
import java.util.UUID;

final class ForgeClientPlatform extends ClientPlatform {
    private static String notice="";
    private static long noticeUntil;
    /** Configure only our relocated logger context, never Minecraft's Log4j configuration. */
    static void initializeLogger(){
        try{
            java.net.URL config=ForgeClientPlatform.class.getResource("/assets/spotify-mod/log4j2-spotify.xml");
            if(config!=null)
                org.apache.logging.log4j.core.config.Configurator.initialize("spotify-mod",ForgeClientPlatform.class.getClassLoader(),config.toURI());
        }catch(Exception e){System.err.println("[spotify-mod] Could not initialize private logger: "+e.getClass().getSimpleName());}
    }
    private Minecraft mc(){return Minecraft.getMinecraft();}
    Path gameDir(){return mc().mcDataDir.toPath();}
    Path configDir(){return mc().mcDataDir.toPath().resolve("config");}
    SpotifyService spotify(){return ForgeSpotifyMod.service();}
    void execute(Runnable r){mc().addScheduledTask(r);}
    boolean inWorld(){return mc().theWorld!=null&&mc().thePlayer!=null;}
    UUID playerId(){return mc().thePlayer==null?null:mc().thePlayer.getUniqueID();}
    String playerName(){return mc().thePlayer==null?"Jogador":mc().thePlayer.getName();}
    String reportPlatform(){return "FORGE_1.8.9";}
    String reportVersion(){var mod=net.minecraftforge.fml.common.Loader.instance().getIndexedModList().get("spotify-mod");return mod==null?"unknown":mod.getVersion();}
    String roomScope(){
        var data=mc().getCurrentServerData();
        if(data!=null)return com.saymuc.spotifymod.party.RelayWire.multiplayerScope(data.serverIP);
        var server=mc().getIntegratedServer();
        return server==null?"":com.saymuc.spotifymod.party.RelayWire.scope("local:"+playerId()+":"+server.getWorldName());
    }
    // Legacy rooms use the distributor-provisioned coordinator. Never send unknown plugin packets.
    boolean nativeRooms(){return false;}
    void sendNativeRoom(String json){throw new IllegalStateException("No native room protocol on this client");}
    boolean roomScreenOpen(){return mc().currentScreen instanceof LegacyRoomsScreen||mc().currentScreen instanceof ClassicLegacyRoomsScreen||mc().currentScreen instanceof ClassicLegacyRoomsScreen.People||mc().currentScreen instanceof ClassicLegacyRoomsScreen.Invites||mc().currentScreen instanceof ClassicLegacyRoomsScreen.RoomConfig||mc().currentScreen instanceof ClassicLegacyRoomsScreen.CreateRoom||mc().currentScreen instanceof ClassicLegacyRoomsScreen.JoinRoom;}
    void refreshRooms(){if(mc().currentScreen instanceof LegacyRoomsScreen screen)screen.changed();}
    void openRooms(Object parent){mc().displayGuiScreen(Boolean.getBoolean("spotify.ui.classicRooms")?new ClassicLegacyRoomsScreen((GuiScreen)parent):new LegacyRoomsScreen((GuiScreen)parent));}
    void notice(String msg){
        if(mc().thePlayer!=null)mc().thePlayer.addChatMessage(new ChatComponentText("[Spotify] "+msg));
        notice=msg;noticeUntil=System.nanoTime()+4_000_000_000L;
    }
    static void clearNotice(){notice="";noticeUntil=0;}
    static void drawNotice(int width){
        if(notice.isEmpty()||System.nanoTime()>=noticeUntil)return;
        var font=Minecraft.getMinecraft().fontRendererObj;
        String text=font.trimStringToWidth(notice,Math.max(1,Math.min(width-22,260)));
        int w=font.getStringWidth(text)+14;
        Gui.drawRect(4,4,4+w,23,0xF0242C31);Gui.drawRect(4,4,6,23,0xFF65D6A4);
        font.drawString(text,11,10,0xFFF5F7F8);
    }
    boolean hasCover(String key){return ForgeCovers.has(key);}
    @Override void retryCover(String key){ForgeCovers.retry(key);}
    void putCover(String key,byte[] data){ForgeCovers.put(key,data);}
}
