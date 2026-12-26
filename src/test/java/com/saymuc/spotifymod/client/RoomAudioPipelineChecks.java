package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;

public final class RoomAudioPipelineChecks {
    static final Track TRACK=track(1);
    static Track track(int i){return new Track(String.format(Locale.ROOT,"spotify:track:%022d",i),"Fixture","Test","",2000);}
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static final class Adapter implements RoomAudioSource {
        final AtomicInteger requests=new AtomicInteger(),closes=new AtomicInteger();
        boolean enabled=true,missing=false,transientError=false;long start=0;
        public boolean configured(){return enabled;}
        public Media open(Track t,long p)throws IOException{
            requests.incrementAndGet();
            if(missing)throw new RoomAudioPlayback.Unavailable("missing");
            if(transientError)throw new IOException("temporary");
            return new Media(){
                final InputStream input=new ByteArrayInputStream(new byte[]{1,2,3});
                final AtomicBoolean closed=new AtomicBoolean();
                public InputStream input(){return input;}
                public long startMs(){return start;}
                public void close()throws IOException{if(closed.compareAndSet(false,true)){closes.incrementAndGet();input.close();}}
            };
        }
    }
    static RoomAudioPlayback.Target target(){return new RoomAudioPlayback.Target(UUID.randomUUID(),TRACK,0,true,1,0,50);}
    static RoomAudioPlayback.Decoder decoder(boolean fail,AtomicInteger closed){
        return new RoomAudioPlayback.Decoder(){
            boolean read;
            public RoomAudioPlayback.Frame next()throws IOException{
                if(fail)throw new IOException("decoder");
                if(read)return null;read=true;
                return new RoomAudioPlayback.Frame(new short[]{1,2},2,44100,2);
            }
            public void close(){closed.incrementAndGet();}
        };
    }
    public static void main(String[] args)throws Exception{
        check(RoomFfmpegBinary.platform("Windows 11","amd64").equals("windows-x86_64"),"Windows native");
        check(RoomFfmpegBinary.platform("Linux","x86_64").equals("linux-x86_64"),"Linux native");
        check(RoomFfmpegBinary.platform("Mac OS X","aarch64").isEmpty(),"unsupported platform");
        Path temp=Files.createTempDirectory("room-ffmpeg-test-");
        try {
            byte[] data={1,2,3};
            byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(data);
            Path target=temp.resolve("valid");
            RoomFfmpegBinary.extract(new ByteArrayInputStream(data),target,digest);
            check(Arrays.equals(data,Files.readAllBytes(target)), "verified native extraction");
            try{
                RoomFfmpegBinary.extract(new ByteArrayInputStream(data),temp.resolve("invalid"),new byte[32]);
                throw new AssertionError("invalid digest accepted");
            }catch(IOException expected){}
        } finally {
            Files.deleteIfExists(temp.resolve("valid"));Files.deleteIfExists(temp.resolve("invalid"));Files.deleteIfExists(temp);
        }
        AtomicLong clock=new AtomicLong();
        Adapter a=new Adapter(),b=new Adapter();a.missing=true;
        RoomAudioResolver resolver=new RoomAudioResolver(List.of(a,b),2,100,clock::get);
        try(var m=resolver.open(TRACK,0)){check(m.startMs()==0,"source fallback");}
        try(var m=resolver.open(TRACK,0)){}
        check(a.requests.get()==1&&b.requests.get()==2,"cached provider preference");
        clock.set(101);
        try(var m=resolver.open(TRACK,0)){}
        check(a.requests.get()==2,"cache expiration");
        for(int i=2;i<=6;i++)try(var m=resolver.open(track(i),0)){}
        check(resolver.cacheSize()==2,"bounded cache");
        resolver.clear();check(resolver.cacheSize()==0,"cache clear");
        a.missing=false;a.transientError=true;int before=b.requests.get();
        try{resolver.open(TRACK,0);throw new AssertionError("transport error hidden");}catch(IOException expected){}
        check(b.requests.get()==before,"no fan-out during transient failure");
        a.transientError=false;a.start=200;b.start=300;
        try{resolver.open(TRACK,0);throw new AssertionError("invalid positions accepted");}
        catch(RoomAudioPlayback.Unavailable expected){}
        check(a.closes.get()==1,"invalid stream released");
        a.start=0;b.start=0;
        int req=a.requests.get(),closedCount=a.closes.get();
        AtomicInteger firstClosed=new AtomicInteger(),fallbackClosed=new AtomicInteger(),fallbackOpened=new AtomicInteger();
        RoomAudioEngine engine=new RoomAudioEngine(a,in->decoder(true,firstClosed),in->{fallbackOpened.incrementAndGet();return decoder(false,fallbackClosed);});
        try(var d=engine.open(target(),0).decoder()){
            check(d.next()!=null&&d.next()==null,"fallback supplies frames");
        }
        check(a.requests.get()-req==2&&firstClosed.get()==1&&fallbackClosed.get()==1&&a.closes.get()-closedCount==2,"fallback ownership");
        engine=new RoomAudioEngine(a,in->decoder(false,firstClosed),in->{fallbackOpened.incrementAndGet();return decoder(false,fallbackClosed);});
        try(var d=engine.open(target(),0).decoder()){check(d.next()!=null&&d.next()==null,"primary decoder");}
        check(fallbackOpened.get()==1,"no external process on normal path");
        int fallbackRequests=a.requests.get();
        engine=new RoomAudioEngine(a,in->{throw new IOException("decoder setup");},in->decoder(false,fallbackClosed));
        try(var d=engine.open(target(),0).decoder()){check(d.next()!=null,"fallback on decoder setup error");}
        check(a.requests.get()==fallbackRequests+2,"setup failure reopens source once");
        // Extracted containers use FFmpeg immediately and are never re-opened as MP3.
        AtomicInteger containerOpens=new AtomicInteger(),containerCloses=new AtomicInteger();
        RoomAudioSource containerSource=new RoomAudioSource(){
            public boolean configured(){return true;}
            public Media open(Track t,long p){
                containerOpens.incrementAndGet();
                return new Media(){public InputStream input(){return new ByteArrayInputStream(new byte[]{1});}
                    public long startMs(){return 0;}public boolean requiresContainerDecoder(){return true;}
                    public void close(){containerCloses.incrementAndGet();}};
            }
        };
        var containerEngine=new RoomAudioEngine(containerSource,in->{throw new AssertionError("MP3-only codec invoked");},in->decoder(false,new AtomicInteger()));
        try(var d=containerEngine.open(target(),0).decoder()){check(d.next()!=null&&d.next()==null,"container route");}
        check(containerOpens.get()==1&&containerCloses.get()==1,"one extraction per container");
        // The only real-media fixture is a locally bundled synthetic sine wave, not a song.
        if(args.length>0){
            if(args.length>1){
                String command=RoomFfmpegBinary.command();
                check(Paths.get(command).isAbsolute()&&Files.isRegularFile(Paths.get(command)), "embedded decoder must be used");
                check(command.equals(RoomFfmpegBinary.command()),"one decoder extraction per JVM");
            }
            try(var d=RoomFfmpeg.decode(Files.newInputStream(Path.of(args[0])))){
                RoomAudioPlayback.Frame frame;double duration=0;int peak=0;
                while((frame=d.next())!=null){
                    duration+=frame.duration();
                    check(frame.count()<=4608,"bounded PCM frame");
                    for(int i=0;i<frame.count();i++)peak=Math.max(peak,Math.abs((int)frame.samples()[i]));
                }
                check(duration>1800&&duration<2400&&peak>100,"FFmpeg real PCM fixture");
            }
            AtomicInteger opened=new AtomicInteger();
            RoomAudioSource fixture=new RoomAudioSource(){
                public boolean configured(){return true;}
                public Media open(Track track,long position)throws IOException{
                    opened.incrementAndGet();
                    return new Media(){
                        final InputStream input=Files.newInputStream(Path.of(args[0]));
                        public InputStream input(){return input;}
                        public long startMs(){return 0;}
                        public void close()throws IOException{input.close();}
                    };
                }
            };
            var realEngine=new RoomAudioEngine(fixture,in->decoder(true,new AtomicInteger()),RoomFfmpeg::decode);
            try(var d=realEngine.open(target(),0).decoder()){
                check(d.next()!=null&&opened.get()==2,"pipeline connects initial decoder error to real PCM");
            }
            try(var d=RoomFfmpeg.decode(new ByteArrayInputStream(new byte[]{1,2,3}))){
                try{d.next();throw new AssertionError("invalid data accepted");}catch(IOException expected){}
            }
            for(String ext:List.of("ogg","webm","m4a","flac","wav")){
                Path file=Path.of(args[0]).resolveSibling("room-audio-fixture."+ext);
                try(var d=RoomFfmpeg.decode(Files.newInputStream(file))){
                    double duration=0;int peak=0;RoomAudioPlayback.Frame frame;
                    while((frame=d.next())!=null){duration+=frame.duration();for(int i=0;i<frame.count();i++)peak=Math.max(peak,Math.abs((int)frame.samples()[i]));}
                    check(duration>1700&&duration<2500&&peak>100,"FFmpeg multi-format PCM: "+ext+" duration="+duration);
                }
            }
            System.out.println("PASS: FFmpeg pipe decode (MP3, OGG, WebM, M4A, FLAC, WAV) and invalid input checks");
        }
        System.out.println("PASS: shared source resolver, cache and decoder fallback checks");
    }
}

