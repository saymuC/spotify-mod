package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.*;

/** Capture the current local timeline before sending CREATE, never a stale room snapshot. */
final class RoomCreateSeed {
    private RoomCreateSeed(){}
    static Command apply(Command create,PlaybackState local,long position){
        if(create.action()!=Action.CREATE||create.source()!=Source.SPOTIFY||create.track()!=null||local.uri().isEmpty())return create;
        if(local.buffering())throw new IllegalArgumentException("Aguarde a música carregar antes de criar a sala.");
        if(!local.uri().matches("spotify:track:[0-9A-Za-z]{22}")||local.durationMs()<1000||local.durationMs()>86_400_000){
            if(!local.playing())return create; // Paused unsupported media does not block an empty room.
            throw new IllegalArgumentException("A faixa atual não está pronta ou não é compatível; pause ou escolha uma música.");
        }
        String cover=local.coverId();
        String art=cover!=null&&cover.matches("[0-9a-fA-F]{40,64}")?"https://i.scdn.co/image/"+cover:"";
        return create.track(new Track(local.uri(),local.title(),local.artist(),art,local.durationMs()))
                .value(Math.max(0,Math.min(position,local.durationMs()))).flag(local.playing());
    }
    static boolean preserve(Room old,Room room,java.util.UUID self,PlaybackState local){
        return old==null&&room!=null&&room.host().equals(self)&&room.current()!=null
                &&room.current().track().uri().equals(local.uri());
    }
}
