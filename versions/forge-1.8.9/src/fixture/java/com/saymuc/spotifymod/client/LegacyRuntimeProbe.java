package com.saymuc.spotifymod.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import com.saymuc.spotifymod.party.RoomProtocol;

/** Runs on actual Java 8 against the final remapped artifact, not the development classes. */
public final class LegacyRuntimeProbe {
    public static void main(String[] args)throws Exception{
        PlayerPreferences prefs=PlayerPreferences.DEFAULT;
        HudProfile profile=prefs.profile().withColor(HudProfile.Element.PLAY,true,0);
        String json=HudProfileJson.exportProfile(profile);
        HudProfile imported=HudProfileJson.importProfile(json);
        require(imported.colors().resolve(HudProfile.Element.PLAY,true,123)==0,"transparent round trip");
        require(PanelLayout.template(imported).visible(HudProfile.Element.PLAY),"transparent hitbox");
        Path dir=Files.createTempDirectory("spotify-legacy-fixture");
        try{
            ConfigFile.write(dir.resolve("config.json"),prefs.withProfile(profile));
            PlayerPreferences loaded=ConfigFile.read(dir.resolve("config.json"));
            require(loaded.profile().colors().override(HudProfile.Element.PLAY,true)==0,"config round trip");
        }finally{Files.deleteIfExists(dir.resolve("config.json"));Files.deleteIfExists(dir);}
        require(RoomProtocol.Command.of(RoomProtocol.Action.CREATE).version()==RoomProtocol.VERSION,"room protocol");
        require(new Lyrics("spotify:track:fixture",false,Collections.singletonList(new Lyrics.Line(0,"fixture"))).indexAt(5)==0,"lyrics");
        require(PlaybackState.EMPTY.withPlaying(true).playing(),"playback record");
        require(new Playhead().update(100,true,0)==100,"playhead");
        int n=0;
        long start=System.nanoTime();
        for(int i=0;i<120000;i++){
            PanelLayout.Placement p=PanelLayout.place(profile,prefs.hudPosition(),320,180);
            n+=p.template().width();
        }
        require(n>0,"layout loop");
        System.out.println("PASS: JVM "+System.getProperty("java.version")+" core smoke, JSON, config, rooms, lyrics, playback; 120k layouts in "+((System.nanoTime()-start)/1000000)+"ms");
    }
    private static void require(boolean v,String label){if(!v)throw new AssertionError(label);}
}
