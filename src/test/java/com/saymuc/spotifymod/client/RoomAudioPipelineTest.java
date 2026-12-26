package com.saymuc.spotifymod.client;
import org.junit.jupiter.api.Test;
class RoomAudioPipelineTest {
    @Test void sourcesAndDecoderFallback()throws Exception{RoomAudioPipelineChecks.main(new String[0]);}
    @Test void packagedDecoder()throws Exception{
        String platform=RoomFfmpegBinary.platform(System.getProperty("os.name",""),System.getProperty("os.arch",""));
        String name=platform.startsWith("windows")?"ffmpeg.exe":"ffmpeg";
        if(RoomFfmpegBinary.class.getResource("/spotify-room-native/ffmpeg/"+platform+"/"+name)!=null)
            RoomAudioPipelineChecks.main(new String[]{"src/test/resources/room-audio-sine.mp3","bundled"});
    }
}
