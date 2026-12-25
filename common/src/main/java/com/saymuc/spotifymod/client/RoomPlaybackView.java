package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Room;
import java.util.regex.Pattern;

/** Guest metadata and timeline are independent of login or the source's decoder health. */
final class RoomPlaybackView {
    private static final Pattern HEX=Pattern.compile("[0-9a-fA-F]{40,64}"),CDN=Pattern.compile("https://i\\.scdn\\.co/image/[0-9a-fA-F]{40,64}");
    private RoomPlaybackView(){}
    static PlaybackState guest(Room room,long position,int volume,boolean buffering){
        if(room==null||room.current()==null)return PlaybackState.EMPTY.withVolume(volume);
        var t=room.current().track();
        return new PlaybackState(t.uri(),t.title(),t.artist(),"",t.durationMs(),
            Math.max(0,Math.min(t.durationMs(),position)),room.playing(),volume,buffering,t.art());
    }
    static String coverUrl(String value){
        if(value==null)return "";
        if(HEX.matcher(value).matches())return "https://i.scdn.co/image/"+value;
        return CDN.matcher(value).matches()?value:"";
    }
}
