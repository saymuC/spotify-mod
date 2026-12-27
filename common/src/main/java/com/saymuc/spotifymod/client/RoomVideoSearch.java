package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.IOException;

/** Resolves any room track through an unrestricted yt-dlp title/artist search, so a listener
 * without Spotify Premium hears the same song the host plays. Peer metadata is only a search
 * term (it follows "--"), never a URL, path or extractor option. */
final class RoomVideoSearch implements RoomAudioSource {
    private static final int MAX_TERM=120;
    private final RoomYtDlp extractor;
    RoomVideoSearch(){this(RoomYtDlp.system());}
    RoomVideoSearch(RoomYtDlp extractor){this.extractor=extractor;}
    @Override public boolean configured(){return true;}
    /** "<artist> - <title>", dropping control characters so it stays a single safe argument. */
    static String query(Track track){
        if(track==null)return "";
        String title=term(track.title()),artist=term(track.artist());
        if(title.isEmpty())return "";
        return artist.isEmpty()?title:artist+" - "+title;
    }
    private static String term(String value){
        if(value==null)return "";
        return value.codePoints().filter(c->!Character.isISOControl(c)).limit(MAX_TERM)
                .collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString().strip();
    }
    @Override public Media open(Track track,long position)throws IOException{
        if(track==null||!SpotifyUri.isCanonicalTrack(track.uri())||position<0)
            throw new RoomAudioPlayback.Unavailable("Faixa inválida");
        String query=query(track);
        if(query.isEmpty())throw new RoomAudioPlayback.Unavailable("Faixa sem título");
        return extractor.openSearch(query);
    }
}
