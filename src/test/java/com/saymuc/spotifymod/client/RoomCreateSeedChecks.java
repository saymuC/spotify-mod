package com.saymuc.spotifymod.client;

import java.util.UUID;
import static com.saymuc.spotifymod.party.RoomProtocol.*;

public final class RoomCreateSeedChecks {
    private static final String URI="spotify:track:0000000000000000000001";
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void capture(){
        var c=Command.of(Action.CREATE).settings("Seeded",8,Permission.ALLOW,"");
        check(RoomCreateSeed.apply(c,PlaybackState.EMPTY,0)==c,"empty creation");
        var state=PlaybackState.EMPTY.withTrack(URI,"Title","Artist","",180_000,"a".repeat(40)).withPosition(42_000).withPlaying(true);
        var command=RoomCreateSeed.apply(c,state,42_000);
        check(command.track().uri().equals(URI)&&command.value()==42_000&&command.flag(),"capture native timeline");
        check(command.track().art().startsWith("https://i.scdn.co/image/"),"cover conversion");
        check(!RoomCreateSeed.apply(c,state.withPlaying(false),42_000).flag(),"preserve paused state");
        check(RoomCreateSeed.apply(c,PlaybackState.EMPTY.withUri("spotify:episode:fixture"),0)==c,"paused unsupported media does not block room");
        try{RoomCreateSeed.apply(c,PlaybackState.EMPTY.withUri("spotify:episode:fixture").withPlaying(true),0);throw new AssertionError("active unsupported media accepted");}catch(IllegalArgumentException expected){}
        UUID self=UUID.randomUUID();
        Room r=new Room(UUID.randomUUID(),"Name",self,8,Permission.ALLOW,false,1,1,
            new Entry(UUID.randomUUID(),self,"Host",command.track()),true,42_000,java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),null);
        check(RoomCreateSeed.preserve(null,r,self,state),"same track continues");
        check(!RoomCreateSeed.preserve(null,r,UUID.randomUUID(),state),"other host must align");
        try{RoomCreateSeed.apply(c,state.withBuffering(true),0);throw new AssertionError("buffering accepted");}catch(IllegalArgumentException expected){}
    }
    public static void searchRouting(){
        check(RoomSearchAccess.of(true,false)==RoomSearchAccess.SPOTIFY,"Premium uses Spotify outside rooms");
        check(RoomSearchAccess.of(true,true)==RoomSearchAccess.SPOTIFY,"Premium uses Spotify inside every room");
        check(RoomSearchAccess.of(false,false)==RoomSearchAccess.LOCKED,"guest outside room cannot search");
        check(RoomSearchAccess.of(false,true)==RoomSearchAccess.SUGGESTION,"guest in room can suggest");
    }
    public static void main(String[] args){capture();searchRouting();System.out.println("PASS: atomic Spotify room creation");}
}
