package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class RoomAudioEndpointTest {
    private static final Track TRACK=new Track("spotify:track:0000000000000000000001","Original & fixture","Sine wave","",2000);
    @TempDir Path temp;
    private static byte[] mp3()throws IOException{
        try(InputStream in=RoomAudioEndpointTest.class.getResourceAsStream("/room-audio-sine.mp3")){assertNotNull(in);return in.readAllBytes();}
    }
    @Test void realMp3ToPcm()throws Exception{
        try(var decoder=RoomMp3.decode(new ByteArrayInputStream(mp3()))){
            double duration=0;long peak=0;int frames=0;RoomAudioPlayback.Frame f;
            while((f=decoder.next())!=null){
                for(int i=0;i<f.count();i++)peak=Math.max(peak,Math.abs((int)f.samples()[i]));
                duration+=f.duration();frames++;
            }
            assertTrue(duration>=1900&&duration<=2300,"decoded duration "+duration);
            assertTrue(frames>60&&peak>500,"audible synthetic PCM");
        }
        byte[] oversized={'I','D','3',4,0,0,127,127,127,127};
        assertThrows(IOException.class,()->RoomMp3.decode(new ByteArrayInputStream(oversized)));
    }
    @Test void configurationAndQuery()throws Exception{
        var config=temp.resolve("room-audio.json");
        assertFalse(RoomAudioEndpoint.load(config).configured());
        Files.writeString(config,"{\"endpoint\":\"https://audio.example.org/stream\"}");
        var endpoint=RoomAudioEndpoint.load(config);
        assertTrue(endpoint.configured());
        var request=endpoint.request(TRACK,500);
        assertEquals("audio.example.org",request.getHost());assertTrue(request.getRawQuery().contains("%26"));assertTrue(request.getRawQuery().contains("startMs=500"));
        for(String u:new String[]{"http://example.org/stream","file:///tmp/music.mp3","https://user@example.org/stream","https://example.org/stream?token=x","https://example.org/stream#x"})
            assertThrows(IllegalArgumentException.class,()->new RoomAudioEndpoint(URI.create(u)),u);
        assertThrows(RoomAudioPlayback.Unavailable.class,()->endpoint.request(new Track("https://evil.invalid","x","y","",2000),0));
    }
    @Test void httpToPcmAndClosure()throws Exception{
        byte[] bytes=mp3();AtomicInteger requests=new AtomicInteger();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/stream",exchange->{
            requests.incrementAndGet();
            var headers=exchange.getResponseHeaders();headers.set("Content-Type","audio/mpeg");
            headers.set("X-Room-Track-Uri",TRACK.uri());headers.set("X-Room-Duration-Ms","2000");headers.set("X-Room-Start-Ms","0");
            exchange.sendResponseHeaders(200,bytes.length);
            try(var out=exchange.getResponseBody()){out.write(bytes);}
            finally{exchange.close();}
        });
        server.start();
        var endpoint=new RoomAudioEndpoint(URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/stream"));
        AtomicInteger frames=new AtomicInteger(),peaks=new AtomicInteger(),released=new AtomicInteger(),volume=new AtomicInteger();
        AtomicLong now=new AtomicLong(1000);
        var playback=new RoomAudioPlayback((t,p)->RoomMp3.open(endpoint,t,p),f->new RoomAudioPlayback.Output(){
            public void write(RoomAudioPlayback.Frame f,int v)throws Exception{
                volume.set(v);for(int i=0;i<f.count();i++)peaks.accumulateAndGet(Math.abs((int)f.samples()[i]),Math::max);
                frames.incrementAndGet();now.addAndGet(Math.round(f.duration()));Thread.sleep(4);
            }
            public long queuedMs(){return 0;}public void pause(boolean b){}public void flush(){}
            public void close(){released.incrementAndGet();}
        },now::get);
        try{
            playback.sync(new RoomAudioPlayback.Target(UUID.randomUUID(),TRACK,0,true,1,now.get(),35));
            RoomAudioPlaybackChecks.await(()->frames.get()>10&&peaks.get()>500,"HTTP MP3 becomes real PCM in output");
            assertEquals(35,volume.get());assertEquals(1,requests.get());
            playback.stop();
            RoomAudioPlaybackChecks.await(()->playback.state()==RoomAudioPlayback.State.IDLE&&released.get()==1,"output released on leave");
        }finally{playback.shutdown();server.stop(0);}
    }
    @Test void rejectsBadResponseWithoutRedirectOrCredentials()throws Exception{
        byte[] bytes=mp3();AtomicInteger redirected=new AtomicInteger();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/other",x->{redirected.incrementAndGet();x.sendResponseHeaders(404,-1);x.close();});
        server.createContext("/redirect",x->{x.getResponseHeaders().set("Location","/other");x.sendResponseHeaders(302,-1);x.close();});
        server.createContext("/bad",x->{
            var headers=x.getResponseHeaders();headers.set("Content-Type","audio/mpeg");
            headers.set("X-Room-Track-Uri","spotify:track:0000000000000000000002");
            headers.set("X-Room-Duration-Ms","2000");headers.set("X-Room-Start-Ms","0");
            x.sendResponseHeaders(200,bytes.length);try(var out=x.getResponseBody()){out.write(bytes);}catch(IOException ignored){}finally{x.close();}
        });
        server.createContext("/forbidden",x->{x.sendResponseHeaders(403,-1);x.close();});
        server.start();
        try{
            String base="http://127.0.0.1:"+server.getAddress().getPort();
            for(String path:new String[]{"/redirect","/bad","/forbidden"})
                assertThrows(RoomAudioPlayback.Unavailable.class,()->new RoomAudioEndpoint(URI.create(base+path)).open(TRACK,0));
            assertEquals(0,redirected.get());
        }finally{server.stop(0);}
    }
}
