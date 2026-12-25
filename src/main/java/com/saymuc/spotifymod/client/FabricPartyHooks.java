package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.saymuc.spotifymod.party.*;
import static com.saymuc.spotifymod.party.RoomProtocol.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

final class FabricPartyHooks {
    private static final Gson GSON=new Gson();
    static void register(){
        ClientPlayNetworking.registerGlobalReceiver(RoomPackets.Update.TYPE,(packet,context)->{
            try{
                Snapshot next=GSON.fromJson(packet.json(),Snapshot.class);
                context.client().execute(()->{PartyClient.get().receiveNative(next);});
            }catch(RuntimeException ignored){}
        });
        ClientPlayConnectionEvents.JOIN.register((handler,sender,client)->PartyClient.get().reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->PartyClient.get().reset());
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(!(screen instanceof PauseScreen)||client.level==null)return;
            var buttons=Screens.getButtons(screen);
            int y=Math.max(4,h-23),x=Math.max(4,w/2-76);
            // Prefer a free bottom row; if other mods occupy it, use a free side.
            for(int candidate=y;candidate>=4;candidate-=22){
                final int cy=candidate, cx=x;
                if(buttons.stream().noneMatch(b->b.getX()<cx+152&&b.getX()+b.getWidth()>cx&&b.getY()<cy+20&&b.getY()+b.getHeight()>cy)){
                    y=candidate;break;
                }
            }
            buttons.add(Button.builder(Component.literal("♫ Salas de música"),b->PartyClient.get().open(screen)).bounds(x,y,152,20).build());
        });
    }
}
