package com.saymuc.spotifymod.client;

import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.nio.file.*;
import java.util.UUID;
import static com.saymuc.spotifymod.party.RoomProtocol.*;

public final class RoomLocalAudioChecks {
    private static final String URI="spotify:track:0000000000000000000001";
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static final class Fake implements RoomLocalAudio.Voice {
        long at; int volume; boolean playing,closed;
        public long position(){return at;}
        public long duration(){return 2000;}
        public boolean playing(){return playing;}
        public void seek(long ms){at=ms;}
        public void play(boolean value){playing=value;}
        public void volume(int percent){volume=percent;}
        public void close(){closed=true;playing=false;}
    }
    public static void capture(){
        var c=Command.of(Action.CREATE).source(Source.SPOTIFY).settings("Seeded",8,Permission.ALLOW,"");
        check(RoomCreateSeed.apply(c,PlaybackState.EMPTY,0)==c,"empty creation");
        var state=PlaybackState.EMPTY.withTrack(URI,"Title","Artist","",180_000,"a".repeat(40)).withPosition(42_000).withPlaying(true);
        var auto=Command.of(Action.CREATE).settings("Automatic",8,Permission.ALLOW,"");
        check(RoomCreateSeed.apply(auto,state,42_000)==auto,"default create never imports Spotify playback");
        check(RoomCreateSeed.apply(auto.source(null),state,42_000).track()==null,"missing source never imports Spotify playback");
        var command=RoomCreateSeed.apply(c,state,42_000);
        check(command.track().uri().equals(URI)&&command.value()==42_000&&command.flag(),"capture native timeline");
        check(command.track().art().startsWith("https://i.scdn.co/image/"),"cover conversion");
        check(!RoomCreateSeed.apply(c,state.withPlaying(false),42_000).flag(),"preserve paused state");
        check(RoomCreateSeed.apply(c,PlaybackState.EMPTY.withUri("spotify:episode:fixture"),0)==c,"paused unsupported media does not block room");
        try{RoomCreateSeed.apply(c,PlaybackState.EMPTY.withUri("spotify:episode:fixture").withPlaying(true),0);throw new AssertionError("active unsupported media accepted");}catch(IllegalArgumentException expected){}
        UUID self=UUID.randomUUID();
        Room r=new Room(UUID.randomUUID(),"Name",self,8,Permission.ALLOW,false,1,1,
            new Entry(UUID.randomUUID(),self,"Host",command.track()),true,42_000,java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),Source.SPOTIFY);
        check(RoomCreateSeed.preserve(null,r,self,state),"same track continues");
        check(!RoomCreateSeed.preserve(null,r,UUID.randomUUID(),state),"other host must align");
        try{RoomCreateSeed.apply(c,state.withBuffering(true),0);throw new AssertionError("buffering accepted");}catch(IllegalArgumentException expected){}
    }
    public static void local()throws Exception{
        Path root=Files.createTempDirectory("room-audio-test");
        try{
            Path file=RoomLocalAudio.path(root,URI);
            byte[] pcm=new byte[44100*2*2];
            try(var wav=new AudioInputStream(new ByteArrayInputStream(pcm),new AudioFormat(44100,16,1,true,false),88200)){
                AudioSystem.write(wav,AudioFileFormat.Type.WAVE,file.toFile());
            }
            try(var in=RoomLocalAudio.validated(file,2000)){check(in.getFrameLength()==88200,"PCM frames");}
            try{RoomLocalAudio.validated(file,25_000);throw new AssertionError("wrong recording duration");}catch(IllegalArgumentException expected){}
            try{RoomLocalAudio.path(root,"../../evil.wav");throw new AssertionError("path traversal");}catch(IllegalArgumentException expected){}
            Fake voice=new Fake();
            RoomLocalAudio player=new RoomLocalAudio(root,(p,d)->voice);
            player.apply(new RoomLocalAudio.Target(URI,2000,500,true,1,1000,35),1000);
            check(voice.at==500&&voice.playing&&voice.volume==35&&player.state()==RoomLocalAudio.State.READY,"local playback");
            player.apply(new RoomLocalAudio.Target(URI,2000,1200,false,2,1200,0),1200);
            check(voice.at==1200&&!voice.playing&&voice.volume==0,"pause seek mute");
            player.apply(new RoomLocalAudio.Target(URI,2000,1300,true,3,1250,0),1250);
            check(!voice.playing,"zero volume suspends mixer output");
            player.apply(new RoomLocalAudio.Target(URI,2000,1800,true,3,1500,20),1500);
            check(voice.at==1800&&voice.playing,"unmute realigns to room clock");
            player.apply(new RoomLocalAudio.Target("",0,0,false,-1,0,0),1300);
            check(voice.closed&&player.state()==RoomLocalAudio.State.IDLE,"release on leave");
            Files.delete(file);
            player.apply(new RoomLocalAudio.Target(URI,2000,0,true,3,9000,20),9000);
            check(player.state()==RoomLocalAudio.State.MISSING,"missing file handled");
            player.shutdown();
        }finally{try(var files=Files.list(root)){for(var file:files.toList())Files.deleteIfExists(file);}Files.deleteIfExists(root);}
    }
    public static void main(String[] args)throws Exception{capture();local();System.out.println("PASS: room creation import and local audio fixture");}
}
