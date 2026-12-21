package com.saymuc.spotifymod.party;

/** Local monotonic timeline: only large or persistent drift triggers a seek. */
public final class PlaybackSync {
    private PlaybackSync(){}
    public static long position(RoomProtocol.Room room,long receivedMs,long nowMs,long halfRtt){
        if(room==null||room.current()==null)return 0;
        return Math.min(room.current().track().durationMs(),Math.max(0,room.positionMs()+
                (room.playing()?Math.max(0,nowMs-receivedMs)+Math.max(0,halfRtt):0)));
    }
    public static boolean seek(long target,long actual,boolean changed,int persistent){
        long drift=Math.abs(target-actual);return changed&&drift>150||drift>1000||drift>500&&persistent>=2;
    }
    public static boolean accepts(long current,long incoming){return incoming>=current;}
}
