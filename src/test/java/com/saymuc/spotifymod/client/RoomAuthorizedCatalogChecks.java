package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class RoomAuthorizedCatalogChecks {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static Track track(int id,long duration){return new Track(String.format(Locale.ROOT,"spotify:track:%022d",id),"Ignored title","Ignored artist","",duration);}
    static InputStream text(String value){return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));}
    static String row(int i,long duration,String source){return track(i,duration).uri()+"\t"+duration+"\t"+source+"\n";}
    public static void main(String[] args)throws Exception{
        if(args.length==2&&args[0].equals("emit")){Files.copy(Path.of(args[1]),System.out);return;}
        Path root=Files.createTempDirectory("room-catalog-test");
        try{
            Path media=Files.createDirectory(root.resolve("room-media"));
            Files.write(media.resolve("a.mp3"),new byte[]{1,2,3});
            Files.write(media.resolve("b.mp3"),new byte[]{4,5,6});
            AtomicInteger calls=new AtomicInteger();
            RoomYtDlp mock=new RoomYtDlp(command->{
                calls.incrementAndGet();
                check(command.get(command.size()-1).equals("https://example.org/authorized.mp3"),"exact catalogue URL");
                check(command.contains("--ignore-config")&&command.contains("--no-playlist")&&command.contains("--"),"restricted invocation");
                return new ProcessBuilder("java","-version").redirectError(ProcessBuilder.Redirect.DISCARD).start();
            });
            var catalog=RoomAuthorizedCatalog.parse(root,text(row(1,2000,"file:a.mp3")+row(2,3000,"file:b.mp3")+row(3,2000,"https://example.org/authorized.mp3")),mock);
            check(catalog.configured(),"catalogue available");
            try(var first=catalog.open(track(1,2000),1000);var second=catalog.open(track(2,3000),0)){
                check(first.startMs()==0&&first.input().read()==1&&second.input().read()==4,"exact recording and independent streams");
            }
            try(var third=catalog.open(track(3,2000),0)){check(third.startMs()==0,"extractor offset");}
            check(calls.get()==1,"one extractor invocation");
            for(Track unknown:List.of(track(4,2000),track(1,8000))){
                try(var rejected=catalog.open(unknown,0)){throw new AssertionError("unapproved track accepted");}
                catch(RoomAudioPlayback.Unavailable expected){}
            }
            check(calls.get()==1,"no external lookup for unknown track");
            for(String invalid:List.of("file:../a.mp3","file:..\\a.mp3","http://example.org/a.mp3","https://x@example.org/a.mp3")){
                try{RoomAuthorizedCatalog.parse(root,text(row(1,2000,invalid)),mock);throw new AssertionError("invalid location: "+invalid);}
                catch(IOException expected){}
            }
            try{RoomAuthorizedCatalog.parse(root,text(row(1,2000,"file:a.mp3")+row(1,2000,"file:b.mp3")),mock);throw new AssertionError("duplicate accepted");}
            catch(IOException expected){}
            if(args.length>0){
                for(int i=0;i<args.length;i++){
                    String file="fixture"+i+".mp3";Files.copy(Path.of(args[i]),media.resolve(file));
                    var local=RoomAuthorizedCatalog.parse(root,text(row(i+10,2000,"file:"+file)),mock);
                    var engine=new RoomAudioEngine(local,RoomFfmpeg::decode,null);
                    var target=new RoomAudioPlayback.Target(UUID.randomUUID(),track(i+10,2000),0,true,1,0,50);
                    try(var decoder=engine.open(target,0).decoder()){
                        RoomAudioPlayback.Frame frame;double duration=0;int peak=0;
                        while((frame=decoder.next())!=null){duration+=frame.duration();for(int j=0;j<frame.count();j++)peak=Math.max(peak,Math.abs((int)frame.samples()[j]));}
                        check(duration>1800&&duration<2400&&peak>100,"fixture decodes to PCM: "+i);
                    }
                }
            }
            if(args.length>0){
                var fakeExtractor=new RoomYtDlp(ignored->new ProcessBuilder("java","-cp",System.getProperty("java.class.path"),
                    RoomAuthorizedCatalogChecks.class.getName(),"emit",args[0]).redirectError(ProcessBuilder.Redirect.DISCARD).start());
                var remote=RoomAuthorizedCatalog.parse(root,text(row(30,2000,"https://example.org/authorized.mp3")),fakeExtractor);
                var engine=new RoomAudioEngine(remote,RoomFfmpeg::decode,null);
                var target=new RoomAudioPlayback.Target(UUID.randomUUID(),track(30,2000),0,true,1,0,50);
                try(var decoder=engine.open(target,0).decoder()){
                    double duration=0;RoomAudioPlayback.Frame frame;
                    while((frame=decoder.next())!=null)duration+=frame.duration();
                    check(duration>1800&&duration<2400,"process stdout reaches PCM decoder");
                }
            }
            System.out.println("PASS: authorized catalog, exact matching, extractor arguments, and PCM fixtures");
        }finally{try(var paths=Files.walk(root)){for(Path path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}}
    }
}
