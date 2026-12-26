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
    @Test void publicCoordinatorRequiresNoSharedKeyAndBoundsRequests()throws Exception{
        AtomicLong clock=new AtomicLong(1000);
        try(var server=new RoomRelay(new InetSocketAddress("127.0.0.1",0),"",dir.resolve("public-bans.txt"),clock::get,true)){
            server.start();
            String create=GSON.toJson(new RelayWire.Request("Host",Command.of(Action.CREATE).settings("Public room",8,Permission.ALLOW,"").track(T).flag(true),true));
            var response=request(server.port(),A,"",create);
            assertEquals(200,response.statusCode());
            var room=GSON.fromJson(response.body(),RelayWire.Response.class).snapshot().room();assertNotNull(room);
            String join=GSON.toJson(new RelayWire.Request("Guest",Command.of(Action.JOIN).target(room.id()).settings(null,0,null,""),false));
            var joined=request(server.port(),B,"",join);assertEquals(200,joined.statusCode());
            assertEquals(2,GSON.fromJson(joined.body(),RelayWire.Response.class).snapshot().room().members().size());
            String list=GSON.toJson(new RelayWire.Request("Host",Command.of(Action.LIST),true));
            for(int n=0;n<19;n++)assertEquals(200,request(server.port(),A,"",list).statusCode());
            assertEquals(429,request(server.port(),A,"",list).statusCode());
            clock.addAndGet(5000);assertEquals(200,request(server.port(),A,"",list).statusCode());
            assertEquals(401,request(server.port(),"bad","",list).statusCode());
        }
    }
    @Test void serverDirectoryAndCrossServerFriends()throws Exception{
        assertEquals(RelayWire.multiplayerScope("EXAMPLE.COM"),RelayWire.multiplayerScope("example.com:25565"));
        assertNotEquals(RelayWire.multiplayerScope("example.com:25566"),RelayWire.multiplayerScope("example.com"));
        AtomicLong clock=new AtomicLong(1000);
        try(var relay=new RoomRelay(new InetSocketAddress("127.0.0.1",0),"",dir.resolve("scope-bans.txt"),clock::get,true)){
            relay.start();
            var a=RelayWire.multiplayerScope("server-a.example");var b=RelayWire.multiplayerScope("server-b.example");
            var host=scopeSend(relay,A,true,a,Command.of(Action.CREATE).settings("Sala A",8,Permission.ALLOW,""));
            assertTrue(host.rooms().get(0).sameServer());
            assertTrue(scopeSend(relay,B,false,b,Command.of(Action.LIST)).rooms().isEmpty());
            assertTrue(scopeSend(relay,B,false,a,Command.of(Action.LIST)).rooms().get(0).sameServer());
            var friend=scopeSend(relay,B,false,b,Command.of(Action.FRIEND).target(RelayWire.identity(A)));
            assertEquals(1,friend.rooms().size());assertTrue(friend.rooms().get(0).friend());assertFalse(friend.rooms().get(0).sameServer());
        }
    }
    private Snapshot scopeSend(RoomRelay relay,String token,boolean premium,String scope,Command command)throws Exception{
        var response=request(relay.port(),token,"",GSON.toJson(new RelayWire.Request("Fixture",command,premium,scope)));
        assertEquals(200,response.statusCode());return GSON.fromJson(response.body(),RelayWire.Response.class).snapshot();
    }
    @Test void actualHttpWithoutMinecraft()throws Exception{
        AtomicLong clock=new AtomicLong(1000);
        try(var relay=new RoomRelay(new InetSocketAddress("127.0.0.1",0),KEY,dir.resolve("bans.txt"),clock::get)){
            relay.start();
            var create=Command.of(Action.CREATE).settings("Relay room",8,Permission.ALLOW,"").track(T).value(42_000).flag(true);
            var guestDenied=send(relay,B,false,create);assertFalse(guestDenied.error().isEmpty());assertNull(guestDenied.room());
            var host=send(relay,A,true,create);assertTrue(host.error().isEmpty());assertEquals(RelayWire.identity(A),host.room().host());
            assertEquals(42_000,host.room().positionMs());assertTrue(host.room().playing());
            var room=host.room().id();
            clock.addAndGet(1000);
            var guest=send(relay,B,false,Command.of(Action.JOIN).target(room).settings(null,0,null,""));
            assertEquals(43_000,guest.room().positionMs());assertEquals(2,guest.room().members().size());
            assertNotEquals(RelayWire.identity(A),RelayWire.identity(B));
            var streaming=send(relay,B,false,Command.of(Action.STATUS).status(Status.STREAMING));
            assertTrue(streaming.error().isEmpty());
            assertTrue(streaming.room().members().stream().anyMatch(m->m.id().equals(RelayWire.identity(B))&&!m.premium()&&m.status()==Status.STREAMING));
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
            var host=send(relay,A,true,Command.of(Action.CREATE).settings("New room",8,Permission.ALLOW,""));
            assertFalse(send(relay,B,false,Command.of(Action.JOIN).target(host.room().id())).error().isEmpty());
            clock.addAndGet(16_000);send(relay,B,false,Command.of(Action.LIST));
            clock.addAndGet(31_000);assertTrue(send(relay,B,false,Command.of(Action.LIST)).rooms().isEmpty());
        }
    }
}
