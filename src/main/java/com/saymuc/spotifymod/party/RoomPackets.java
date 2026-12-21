package com.saymuc.spotifymod.party;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Separate directions and byte bounds; incompatible clients never receive party packets. */
public final class RoomPackets {
    private RoomPackets() {}
    public record Request(String json) implements CustomPacketPayload {
        public static final Type<Request> TYPE=new Type<>(Identifier.fromNamespaceAndPath("spotify-mod","room_command_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=new StreamCodec<>(){
            public Request decode(RegistryFriendlyByteBuf b){return new Request(b.readUtf(RoomProtocol.MAX_COMMAND));}
            public void encode(RegistryFriendlyByteBuf b,Request p){b.writeUtf(p.json,RoomProtocol.MAX_COMMAND);}
        };
        public Type<Request> type(){return TYPE;}
    }
    public record Update(String json) implements CustomPacketPayload {
        public static final Type<Update> TYPE=new Type<>(Identifier.fromNamespaceAndPath("spotify-mod","room_snapshot_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Update> CODEC=new StreamCodec<>(){
            public Update decode(RegistryFriendlyByteBuf b){return new Update(b.readUtf(RoomProtocol.MAX_SNAPSHOT));}
            public void encode(RegistryFriendlyByteBuf b,Update p){b.writeUtf(p.json,RoomProtocol.MAX_SNAPSHOT);}
        };
        public Type<Update> type(){return TYPE;}
    }
    public static void register(){
        PayloadTypeRegistry.playC2S().register(Request.TYPE,Request.CODEC);
        PayloadTypeRegistry.playS2C().register(Update.TYPE,Update.CODEC);
    }
}
