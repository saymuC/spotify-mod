package com.saymuc.spotifymod.party;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.net.*;
import java.net.http.*;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
import static com.saymuc.spotifymod.party.RoomProtocol.*;

class RoomRelayTest {
    private static final Gson GSON=new Gson();
    private static final String KEY="fixture-relay-access-key";
    private static final String A="a".repeat(64),B="b".repeat(64);
    private static final Track T=new Track("spotify:track:0000000000000000000001","Test","Artist","",180_000);
    @TempDir Path dir;
    private HttpResponse<String> request(int port,String token,String key,String body)throws Exception{
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build().send(HttpRequest.newBuilder(
            URI.create("http://127.0.0.1:"+port+"/v1/room")).timeout(Duration.ofSeconds(5))
            .header("Authorization","Bearer "+token).header("X-Room-Key",key)
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    private Snapshot send(RoomRelay server,String token,boolean premium,Command c)throws Exception{
        var reply=request(server.port(),token,KEY,GSON.toJson(new RelayWire.Request("Same nickname",c,premium)));
        assertEquals(200,reply.statusCode(),reply.body());
        var response=GSON.fromJson(reply.body(),RelayWire.Response.class);
        assertNotNull(response.epoch());return response.snapshot();
    }
    @Test void automaticSharedCatalogueForPremiumAndFreeHosts()throws Exception{
        var clock=new AtomicLong(1000);
        try(var relay=new RoomRelay(new InetSocketAddress("127.0.0.1",0),KEY,dir.resolve("automatic-bans.txt"),clock::get)){
            relay.start();
            // No source passed by the caller, irrespective of playback capability.
            var host=send(relay,A,true,Command.of(Action.CREATE).settings("Automatic",8,Permission.ALLOW,""));
            assertTrue(host.error().isEmpty());assertEquals(Source.AUDIUS,host.room().source());assertNull(host.room().current());
            var guest=send(relay,B,false,Command.of(Action.JOIN).target(host.room().id()));
            assertTrue(guest.error().isEmpty());assertEquals(Source.AUDIUS,guest.room().source());
            Track track=new Track("audius:track:Fixture1","Public fixture","Artist","",180_000);
            var playing=send(relay,B,false,Command.of(Action.ADD).track(track));
            assertTrue(playing.error().isEmpty());assertEquals(track,playing.room().current().track());
            assertTrue(send(relay,A,true,Command.of(Action.TRANSFER).target(RelayWire.identity(B))).error().isEmpty());
            assertTrue(send(relay,B,false,Command.of(Action.CLOSE).flag(true)).error().isEmpty());
            var free=send(relay,B,false,Command.of(Action.CREATE).settings("Automatic free",8,Permission.ALLOW,""));
            assertTrue(free.error().isEmpty());assertEquals(Source.AUDIUS,free.room().source());
        }
    }
    @Test void actualHttpWithoutMinecraft()throws Exception{
        AtomicLong clock=new AtomicLong(1000);
        try(var relay=new RoomRelay(new InetSocketAddress("127.0.0.1",0),KEY,dir.resolve("bans.txt"),clock::get)){
            relay.start();
            var create=Command.of(Action.CREATE).source(Source.SPOTIFY).settings("Relay room",8,Permission.ALLOW,"").track(T).value(42_000).flag(true);
            var guestDenied=send(relay,B,false,create);assertFalse(guestDenied.error().isEmpty());assertNull(guestDenied.room());
            var host=send(relay,A,true,create);assertTrue(host.error().isEmpty());assertEquals(RelayWire.identity(A),host.room().host());
            assertEquals(42_000,host.room().positionMs());assertTrue(host.room().playing());
            var room=host.room().id();
            clock.addAndGet(1000);
            var guest=send(relay,B,false,Command.of(Action.JOIN).target(room).settings(null,0,null,""));
            assertEquals(43_000,guest.room().positionMs());assertEquals(2,guest.room().members().size());
            assertNotEquals(RelayWire.identity(A),RelayWire.identity(B));
            assertFalse(send(relay,B,false,Command.of(Action.PAUSE)).error().isEmpty());
            assertTrue(send(relay,A,true,Command.of(Action.PAUSE)).error().isEmpty());
            assertFalse(send(relay,B,false,Command.of(Action.LIST)).room().playing());
            assertTrue(send(relay,B,false,Command.of(Action.SUGGEST).track(T)).error().isEmpty());
            assertEquals(1,send(relay,A,true,Command.of(Action.LIST)).room().suggestions().size());
            assertTrue(send(relay,A,true,Command.of(Action.KICK).target(RelayWire.identity(B))).error().isEmpty());
            assertFalse(send(relay,B,false,Command.of(Action.JOIN).target(room)).error().isEmpty());
            clock.addAndGet(10_000);
            assertTrue(send(relay,B,false,Command.of(Action.JOIN).target(room)).error().isEmpty());
            assertTrue(send(relay,A,true,Command.of(Action.BAN).target(RelayWire.identity(B))).error().isEmpty());
            assertFalse(send(relay,B,true,Command.of(Action.JOIN).target(room)).error().isEmpty());
            assertEquals(401,request(relay.port(),A,"wrong","{}").statusCode());
            assertEquals(400,request(relay.port(),A,KEY,"{}").statusCode());
            assertEquals(413,request(relay.port(),A,KEY,"a".repeat(RelayWire.MAX_REQUEST+1)).statusCode());
        }
        try(var relay=new RoomRelay(new InetSocketAddress("127.0.0.1",0),KEY,dir.resolve("bans.txt"),clock::get)){
            relay.start();
            var host=send(relay,A,true,Command.of(Action.CREATE).source(Source.SPOTIFY).settings("New room",8,Permission.ALLOW,""));
            assertFalse(send(relay,B,false,Command.of(Action.JOIN).target(host.room().id())).error().isEmpty());
            clock.addAndGet(16_000);send(relay,B,false,Command.of(Action.LIST));
            clock.addAndGet(31_000);assertTrue(send(relay,B,false,Command.of(Action.LIST)).rooms().isEmpty());
        }
    }
}
