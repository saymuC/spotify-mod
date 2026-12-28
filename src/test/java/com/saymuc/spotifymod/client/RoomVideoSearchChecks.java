package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Peer metadata only becomes a search term; the extractor is a controlled child process. */
public final class RoomVideoSearchChecks {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static Track track(String title,String artist){
        return new Track("spotify:track:0000000000000000000001",title,artist,"",2000);
    }
    public static void main(String[] args)throws Exception{
        if(args.length==2&&args[0].equals("emit")){Files.copy(Path.of(args[1]),System.out);return;}
        if(args.length==1&&args[0].equals("fail"))System.exit(1);
        String cmd=RoomYtDlpBinary.command();
        check(Path.of(cmd).isAbsolute()||cmd.equals("yt-dlp")||cmd.equals("yt-dlp.exe"),
                "bundled executable or system yt-dlp on PATH");
        check(RoomVideoSearch.query(track("Song","Artist")).equals("Artist - Song"),"artist - title");
        check(RoomVideoSearch.query(track("Song\tName\n","")).equals("SongName"),"blank artist and control characters");
        check(RoomVideoSearch.query(track("","Artist")).isEmpty(),"missing title");
        check(RoomVideoSearch.query(null).isEmpty(),"null track");
        List<String> command=RoomYtDlp.searchArguments("Artist - Song");
        check(command.get(command.size()-1).equals("ytsearch1:Artist - Song"),"search target");
        check(command.indexOf("--")==command.size()-2,"the query is the only argument after --");
        check(command.stream().filter("ytsearch1:Artist - Song"::equals).count()==1,"single search target");
        // HLS audio first: fragment-resumable and far less prone to the intermittent media 403.
        check(command.stream().anyMatch(s->s.startsWith("bestaudio[protocol^=m3u8]")),"prefers HLS audio");
        check("3".equals(command.get(command.indexOf("--fragment-retries")+1)),"bounded fragment retries");
        List<String> injected=RoomYtDlp.searchArguments("--exec=rm -rf /");
        check(injected.get(injected.size()-1).equals("ytsearch1:--exec=rm -rf /"),"option-looking title stays a search term");
        Path media=Files.createTempFile("room-video-search-",".mp3");
        Files.write(media,new byte[]{7,8,9});
        try{
            AtomicReference<List<String>> seen=new AtomicReference<>();
            RoomYtDlp extractor=new RoomYtDlp(c->{
                seen.set(c);
                return new ProcessBuilder("java","-cp",System.getProperty("java.class.path"),
                        RoomVideoSearchChecks.class.getName(),"emit",media.toString())
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            });
            RoomVideoSearch source=new RoomVideoSearch(extractor);
            check(source.configured(),"always configured");
            try(RoomAudioSource.Media media1=source.open(track("Song","Artist"),500)){
                check(media1.startMs()==0,"stream starts at zero");
                check(Arrays.equals(new byte[]{7,8,9},media1.input().readAllBytes()),"streamed bytes reach the caller");
            }
            check(seen.get().get(seen.get().size()-1).equals("ytsearch1:Artist - Song"),"extractor receives the search term");
            for(Track invalid:List.of(track("","Artist"),new Track("not-a-uri","Song","Artist","",2000))){
                try{source.open(invalid,0);throw new AssertionError("invalid track accepted");}
                catch(RoomAudioPlayback.Unavailable expected){}
            }
            try{source.open(track("Song","Artist"),-1);throw new AssertionError("negative position accepted");}
            catch(RoomAudioPlayback.Unavailable expected){}
            // A failing extractor process (e.g. intermittent HTTP 403) must stay retryable, not
            // become a permanent Unavailable.
            RoomYtDlp failing=new RoomYtDlp(c->new ProcessBuilder("java","-cp",System.getProperty("java.class.path"),
                    RoomVideoSearchChecks.class.getName(),"fail").redirectError(ProcessBuilder.Redirect.DISCARD).start());
            try(var bad=new RoomVideoSearch(failing).open(track("Song","Artist"),0)){
                bad.input().readAllBytes();
                throw new AssertionError("non-zero extractor exit accepted");
            }catch(RoomAudioPlayback.Unavailable unexpected){
                throw new AssertionError("extractor failure must be retryable, not Unavailable");
            }catch(IOException expected){}
        }finally{Files.deleteIfExists(media);}
        System.out.println("PASS: yt-dlp title/artist search source, argument isolation and streamed media");
    }
}
