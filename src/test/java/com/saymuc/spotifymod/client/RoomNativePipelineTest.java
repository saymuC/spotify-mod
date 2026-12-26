package com.saymuc.spotifymod.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

/** No network music: the actual packaged tools consume generated, local MP3 fixtures. */
class RoomNativePipelineTest {
    private InputStream fixture(String name){return getClass().getResourceAsStream("/"+name);}
    private void decode(RoomAudioPlayback.Decoder decoder)throws Exception{
        try(decoder){
            double duration=0;int peak=0;RoomAudioPlayback.Frame frame;
            while((frame=decoder.next())!=null){
                duration+=frame.duration();assertTrue(frame.count()<=4608);
                for(int i=0;i<frame.count();i++)peak=Math.max(peak,Math.abs((int)frame.samples()[i]));
            }
            assertTrue(duration>1700&&duration<2500,"decoded duration="+duration);
            assertTrue(peak>100,"non-silent PCM");
        }
    }
    @Test void nativeLavaDecoder()throws Exception{
        for(String file:new String[]{"room-audio-sine.mp3","room-audio-220.mp3","room-audio-880.mp3"}){
            try(InputStream input=fixture(file)){assertNotNull(input);decode(RoomLavaMp3.decode(input));}
        }
    }
    @Test void realBundledExtractorToNativePcm()throws Exception{
        String platform=RoomFfmpegBinary.platform(System.getProperty("os.name"),System.getProperty("os.arch"));
        String filename=platform.startsWith("windows")?"yt-dlp.exe":"yt-dlp";
        Assumptions.assumeTrue(!platform.isEmpty()&&getClass().getResource("/spotify-room-native/yt-dlp/"+platform+"/"+filename)!=null,
            "native resources are provided by distribution CI");
        String exe=RoomYtDlpBinary.command();assertTrue(Paths.get(exe).isAbsolute());assertEquals(exe,RoomYtDlpBinary.command());
        Process version=new ProcessBuilder(exe,"--ignore-config","--version").redirectErrorStream(true).start();
        try{assertTrue(version.waitFor(30,TimeUnit.SECONDS));assertEquals(0,version.exitValue());assertEquals("2026.12.12",new String(version.getInputStream().readAllBytes()).strip());}
        finally{version.destroyForcibly();}
        byte[] mp3;try(InputStream input=fixture("room-audio-sine.mp3")){assertNotNull(input);mp3=input.readAllBytes();}
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/fixture.mp3",exchange->{
            try{exchange.getResponseHeaders().set("Content-Type","audio/mpeg");
                if(exchange.getRequestMethod().equals("HEAD")){exchange.getResponseHeaders().set("Content-Length",Integer.toString(mp3.length));exchange.sendResponseHeaders(200,-1);}
                else{exchange.sendResponseHeaders(200,mp3.length);exchange.getResponseBody().write(mp3);}
            }finally{exchange.close();}
        });
        server.start();
        try(var stream=RoomYtDlp.system().open(URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/fixture.mp3"))){
            decode(RoomLavaMp3.decode(stream.input()));
        }finally{server.stop(0);}
    }
}
