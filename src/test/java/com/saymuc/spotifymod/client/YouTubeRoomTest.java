package com.saymuc.spotifymod.client;

import com.google.gson.*;
import com.saymuc.spotifymod.party.RoomProtocol.Track;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.net.http.*;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class YouTubeRoomTest {
    private static final Track TRACK=new Track("spotify:track:0000000000000000000001","Canção","Artist","",180000);
    static JsonObject json(String text){return JsonParser.parseString(text).getAsJsonObject();}
    static JsonObject hits(){return json("""
        {"items":[{"id":{"videoId":"WrongArtist"}},{"id":{"videoId":"BadDuration"}},{"id":{"videoId":"RightTrack1"}},{"id":{"videoId":"NotEmbed123"}},{"id":{"videoId":"LiveTrack11"}}]}
        """);}
    static String video(String id,String title,String channel,String duration,boolean embed,String live){
        return """
        {"id":"%s","snippet":{"title":"%s","channelTitle":"%s","liveBroadcastContent":"%s"},
        "contentDetails":{"duration":"%s"},"status":{"embeddable":%s,"privacyStatus":"public"}}
        """.formatted(id,title,channel,live,duration,embed);
    }
    @Test void strictMatchOnlyOfficialMetadata()throws Exception{
        AtomicInteger requests=new AtomicInteger();
        String id=YouTubeRoomLookup.match(TRACK,(path,query)->{
            requests.incrementAndGet();
            if(path.equals("search")){assertTrue(query.contains("videoEmbeddable=true"));return hits();}
            assertEquals("videos",path);
            return json("{\"items\":["+String.join(",",
                video("WrongArtist","Canção","Another artist","PT3M",true,"none"),
                video("BadDuration","Artist - Canção","Artist","PT4M",true,"none"),
                video("RightTrack1","Canção","Artist - Topic","PT3M1S",true,"none"),
                video("NotEmbed123","Artist - Canção","Artist","PT3M",false,"none"),
                video("LiveTrack11","Artist - Canção","Artist","PT3M",true,"live"))+"]}");
        });
        assertEquals("RightTrack1",id);assertEquals(2,requests.get());
    }
    @Test void noMatchAndFailure()throws Exception{
        assertEquals("",YouTubeRoomLookup.match(TRACK,(path,q)->path.equals("search")?hits():
            json("{\"items\":["+video("RightTrack1","Canção (Live)","Artist","PT3M",true,"none")+"]}")));
        assertThrows(IOException.class,()->YouTubeRoomLookup.match(TRACK,(path,q)->json("{}")));
        assertThrows(IOException.class,()->YouTubeRoomLookup.match(TRACK,(path,q)->{throw new IOException("fixture");}));
        var lookup=new YouTubeRoomLookup(Runnable::run,false,(p,q)->{throw new AssertionError("Disabled request");});
        try{lookup.lookup(TRACK,v->assertEquals("",v));}finally{lookup.shutdown();}
    }
    @Test void cacheAndLatestRequest()throws Exception{
        AtomicInteger calls=new AtomicInteger();
        var lookup=new YouTubeRoomLookup(Runnable::run,true,(path,q)->{calls.incrementAndGet();return path.equals("search")?hits():
            json("{\"items\":["+video("RightTrack1","Canção","Artist","PT3M",true,"none")+"]}");});
        try{
            var first=new CompletableFuture<String>();lookup.lookup(TRACK,first::complete);assertEquals("RightTrack1",first.get(3,TimeUnit.SECONDS));
            var cached=new CompletableFuture<String>();lookup.lookup(TRACK,cached::complete);assertEquals("RightTrack1",cached.get(3,TimeUnit.SECONDS));
            assertEquals(2,calls.get());
        }finally{lookup.shutdown();}
    }
    @Test void actualLocalHttpAndStop()throws Exception{
        var player=new YouTubeRoomPlayer();HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        try{
            URI uri=player.open();assertEquals("127.0.0.1",uri.getHost());
            var page=get(http,uri);assertEquals(200,page.statusCode());assertTrue(page.body().contains("https://www.youtube.com/iframe_api"));
            assertTrue(page.body().contains("document.hasFocus()"));assertTrue(page.body().contains("visibilitychange"));
            assertEquals(404,get(http,uri.resolve("/wrong/state")).statusCode());
            URI state=URI.create(uri+"/state");assertEquals("null",get(http,state).body());
            player.sync("RightTrack1",12345,false,37,1);
            var view=json(get(http,state).body());assertEquals("RightTrack1",view.get("videoId").getAsString());
            assertEquals(12345,view.get("positionMs").getAsLong());assertFalse(view.get("playing").getAsBoolean());
            assertEquals(37,view.get("volume").getAsInt());assertTrue(player.recentlyPolled());
            player.sync("https://evil.invalid",0,true,100,2);assertEquals("",json(get(http,state).body()).get("videoId").getAsString());
            player.stop();assertEquals("null",get(http,state).body());assertFalse(player.recentlyPolled());
            player.shutdown();URI replacement=player.open();assertNotEquals(uri,replacement);
            assertEquals("null",get(http,URI.create(replacement+"/state")).body());
        }finally{player.shutdown();}
    }
    private static HttpResponse<String> get(HttpClient client,URI uri)throws Exception{
        return client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).GET().build(),HttpResponse.BodyHandlers.ofString());
    }
}
