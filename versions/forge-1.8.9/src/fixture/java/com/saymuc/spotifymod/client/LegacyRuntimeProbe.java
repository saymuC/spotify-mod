package com.saymuc.spotifymod.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import com.saymuc.spotifymod.party.RoomProtocol;
import com.saymuc.spotifymod.party.RoomManager;
import com.saymuc.spotifymod.party.RelayWire;
import com.saymuc.spotifymod.report.ReportProof;
import com.saymuc.spotifymod.report.ReportSendGate;
import java.util.UUID;

/** Runs on actual Java 8 against the final remapped artifact, not the development classes. */
public final class LegacyRuntimeProbe {
    public static void main(String[] args)throws Exception{
        verifyPrivateLogging();
        PlayerPreferences prefs=PlayerPreferences.DEFAULT;
        HudProfile profile=prefs.profile().withColor(HudProfile.Element.PLAY,true,0);
        String json=HudProfileJson.exportProfile(profile);
        HudProfile imported=HudProfileJson.importProfile(json);
        require(imported.colors().resolve(HudProfile.Element.PLAY,true,123)==0,"transparent round trip");
        require(PanelLayout.template(imported).visible(HudProfile.Element.PLAY),"transparent hitbox");
        Path dir=Files.createTempDirectory("spotify-legacy-fixture");
        try{
            // Construct the actual pinned playback library without performing a login or fetching music.
            SpotifyService service=new SpotifyService(dir.toFile());
            require(service.sessionConfiguration(dir.resolve("credentials.json").toFile()).connectionTimeout==10,"librespot builder/linkage");
            require(!service.isConnected(),"fixture must remain offline");
            service.close();
            ConfigFile.write(dir.resolve("config.json"),prefs.withProfile(profile));
            PlayerPreferences loaded=ConfigFile.read(dir.resolve("config.json"));
            require(loaded.profile().colors().override(HudProfile.Element.PLAY,true)==0,"config round trip");
        }finally{Files.deleteIfExists(dir.resolve("config.json"));Files.deleteIfExists(dir);}
        require(RoomProtocol.Command.of(RoomProtocol.Action.CREATE).version()==RoomProtocol.VERSION,"room protocol");
        UUID host=UUID.randomUUID(),guest=UUID.randomUUID();
        RoomManager manager=new RoomManager(()->0L);
        manager.connect(host,"Host");manager.connect(guest,"Guest");
        require(manager.execute(host,RoomProtocol.Command.of(RoomProtocol.Action.CAPABILITY).flag(true)).isEmpty(),"premium host");
        require(manager.execute(host,RoomProtocol.Command.of(RoomProtocol.Action.CREATE).settings("Fixture",8,RoomProtocol.Permission.ALLOW,"")).isEmpty(),"create room");
        UUID id=manager.snapshot(host,"",0).room().id();
        require(manager.execute(guest,RoomProtocol.Command.of(RoomProtocol.Action.JOIN).target(id).settings(null,0,null,"")).isEmpty(),"join room");
        require(manager.snapshot(guest,"",0).room().members().size()==2,"both members");
        require(RelayWire.token("fixture",RelayWire.endpoint("http://localhost:8080")).length()==64,"relay token derivation");
        String hash=ReportProof.hash("fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String ticket="90000.aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa."+hash+
            ".bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
        String proof=ReportProof.solve(ticket);
        require(ReportProof.verify(ticket,proof),"report proof on Java 8");
        ReportSendGate reportGate=new ReportSendGate();
        require(reportGate.begin(0)==0,"report first admission");reportGate.finish();
        require(reportGate.begin(29_000_000_000L)==1&&reportGate.begin(30_000_000_000L)==0,"report cooldown on Java 8");
        reportGate.finish();
        TransportWatchdog transport=new TransportWatchdog();
        require(transport.dropped(0),"transport drop");
        TransportWatchdog.Attempt attempt=transport.claim(TransportWatchdog.TIMEOUT);
        require(attempt!=null&&transport.begin(attempt),"bounded recovery");
        require(transport.succeeded(attempt,TransportWatchdog.TIMEOUT),"recovery success");
        require(new Lyrics("spotify:track:fixture",false,Collections.singletonList(new Lyrics.Line(0,"fixture"))).indexAt(5)==0,"lyrics");
        require(PlaybackState.EMPTY.withPlaying(true).playing(),"playback record");
        require(new Playhead().update(100,true,0)==100,"playhead");
        if(args.length>0){
            String extractor=RoomYtDlpBinary.command();
            require(java.nio.file.Paths.get(extractor).isAbsolute(),"bundled extractor selected");
            // Exercise the real extractor launcher (ProcessBuilder + stderr drain) on Java 8:
            // a Java 9+ API there would throw an Error the Java-8 build must never ship.
            Process version=RoomYtDlp.launchProcess(java.util.Arrays.asList("yt-dlp","--ignore-config","--version"));
            try{require(version.waitFor(30,java.util.concurrent.TimeUnit.SECONDS)&&version.exitValue()==0,"extractor on Java 8");}
            finally{version.destroyForcibly();}
            try(RoomAudioPlayback.Decoder decoder=RoomLavaMp3.decode(Files.newInputStream(java.nio.file.Paths.get(args[0])))){
                double duration=0;RoomAudioPlayback.Frame frame;
                while((frame=decoder.next())!=null)duration+=frame.duration();
                require(duration>1700&&duration<2500,"LavaPlayer JNI PCM on Java 8");
            }
            String executable=RoomFfmpegBinary.command();
            require(java.nio.file.Paths.get(executable).isAbsolute(),"bundled native decoder selected");
            try(RoomAudioPlayback.Decoder decoder=RoomFfmpeg.decode(Files.newInputStream(java.nio.file.Paths.get(args[0])))){
                double duration=0;
                RoomAudioPlayback.Frame frame;
                while((frame=decoder.next())!=null)duration+=frame.duration();
                require(duration>1800&&duration<2400,"bundled decoder PCM on Java 8");
            }
        }
        int n=0;
        long start=System.nanoTime();
        for(int i=0;i<120000;i++){
            PanelLayout.Placement p=PanelLayout.place(profile,prefs.hudPosition(),320,180);
            n+=p.template().width();
        }
        require(n>0,"layout loop");
        HudRenderer renderer=new HudRenderer();FixtureCanvas canvas=new FixtureCanvas();
        PlaybackState state=new PlaybackState("spotify:track:fixture","Fixture — título muito longo","Artist","",180000,30000,true,50,false,"");
        HudRenderer.View view=new HudRenderer.View(state,new Lyrics(state.uri(),false,Collections.singletonList(new Lyrics.Line(0,"Fixture line")),false),30000,true);
        PanelLayout.Placement placement=PanelLayout.place(profile,prefs.hudPosition(),320,180);
        canvas.playBounds=placement.template().rect(HudProfile.Element.PLAY);
        long renderStart=System.nanoTime();
        for(int i=0;i<10000;i++)renderer.draw(canvas,placement,view,prefs.withProfile(profile),true,false,false,-1,-1);
        require(canvas.depth==0&&canvas.playIcon,"downgraded HUD draws transparent button");
        require(!canvas.playBackground,"transparent button must not paint its background");
        require(System.nanoTime()-renderStart<5_000_000_000L,"recording HUD CPU regression");
        System.out.println("PASS: JVM "+System.getProperty("java.version")+" core smoke, JSON, config, rooms, lyrics, playback; 120k layouts in "+((System.nanoTime()-start)/1000000)+"ms");
    }
    /** Exercise ServiceLoader, not just Log4j's independent direct API. */
    private static void verifyPrivateLogging() throws Exception {
        Class<?> factory=Class.forName("com.saymuc.spotifymod.internal.org.slf4j.LoggerFactory");
        Object implementation=factory.getMethod("getILoggerFactory").invoke(null);
        require(implementation.getClass().getName().equals(
            "com.saymuc.spotifymod.internal.org.apache.logging.slf4j.Log4jLoggerFactory"),
            "SLF4J service provider must be private and active");
    }
    private static final class FixtureCanvas implements HudCanvas {
        int depth;
        boolean playIcon,playBackground;
        PanelLayout.Rect playBounds;
        public void push(){depth++;}public void pop(){if(--depth<0)throw new IllegalStateException("transform stack");}
        public void translate(float x,float y){}public void scale(float s){}
        public void fill(int x,int y,int r,int b,int color){
            if(playBounds!=null&&x==playBounds.x()&&y==playBounds.y()&&r==x+playBounds.w()&&b==y+playBounds.h())playBackground=true;
        }
        public void text(String s,int x,int y,int c){if(s.equals("||")&&(c>>>24)>0)playIcon=true;}
        public void centered(String s,int x,int y,int c){text(s,x,y,c);}
        public int width(String s){return s.length()*6;}public int lineHeight(){return 9;}
        public Object fontIdentity(){return this;}
        public boolean cover(String uri,int x,int y,int size){return false;}
        public String keyLabel(String action){return "K";}
    }
    private static void require(boolean v,String label){if(!v)throw new AssertionError(label);}
}

