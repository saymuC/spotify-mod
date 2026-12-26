package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.IOException;
import java.util.*;
import java.util.function.LongSupplier;

/** Exact-track source selection. Only source indices and expiry times are cached, never audio,
 * URLs, tokens or title/artist search results. No networking on the game thread. */
final class RoomAudioResolver implements RoomAudioSource {
    private record Key(String uri,long duration){}
    private record Selection(int adapter,long expires){}
    private final List<RoomAudioSource> sources;
    private final LongSupplier clock;
    private final int capacity;
    private final long ttl;
    private final LinkedHashMap<Key,Selection> cache=new LinkedHashMap<>(16,.75f,true);

    RoomAudioResolver(List<RoomAudioSource> sources){
        this(sources,128,5*60_000L,()->System.nanoTime()/1_000_000);
    }
    RoomAudioResolver(List<RoomAudioSource> sources,int capacity,long ttl,LongSupplier clock){
        if(capacity<1||ttl<1||sources.size()>16)throw new IllegalArgumentException("Invalid resolver bounds");
        this.sources=List.copyOf(sources);this.capacity=capacity;this.ttl=ttl;this.clock=clock;
    }
    @Override public boolean configured(){return sources.stream().anyMatch(RoomAudioSource::configured);}
    synchronized void clear(){cache.clear();}
    synchronized int cacheSize(){return cache.size();}
    private synchronized int cached(Key key){
        Selection found=cache.get(key);
        if(found==null)return -1;
        if(clock.getAsLong()>=found.expires()){cache.remove(key);return -1;}
        return found.adapter();
    }
    private synchronized void remember(Key key,int index){
        cache.put(key,new Selection(index,clock.getAsLong()+ttl));
        while(cache.size()>capacity){var it=cache.keySet().iterator();it.next();it.remove();}
    }
    private synchronized void forget(Key key){cache.remove(key);}
    @Override public Media open(Track track,long position)throws IOException{
        if(track==null||!SpotifyUri.isCanonicalTrack(track.uri())||track.durationMs()<1000||
                track.durationMs()>3_600_000||position<0||position>=track.durationMs())
            throw new RoomAudioPlayback.Unavailable("Faixa ou posição inválida");
        Key key=new Key(track.uri(),track.durationMs());
        int preferred=cached(key);
        for(int order=-1;order<sources.size();order++){
            int index=order==-1?preferred:order;
            if(index<0||(order>=0&&index==preferred))continue;
            RoomAudioSource source=sources.get(index);
            if(!source.configured())continue;
            try{
                Media media=source.open(track,position);
                if(media==null)throw new RoomAudioPlayback.Unavailable("Fonte sem áudio");
                if(media.startMs()<0||media.startMs()>position||media.startMs()>=track.durationMs()){
                    try{media.close();}catch(IOException ignored){}
                    throw new RoomAudioPlayback.Unavailable("Posição incompatível");
                }
                remember(key,index);
                return media;
            }catch(RoomAudioPlayback.Unavailable absent){
                // Permanent/unavailable source: try the next explicitly registered adapter.
                forget(key);
            }catch(IOException transientFailure){
                // Let the bounded playback retry policy handle transient transport failures.
                // Do not fan out requests or cache a temporary failure.
                throw transientFailure;
            }
        }
        throw new RoomAudioPlayback.Unavailable("Nenhuma fonte autorizada disponível");
    }
}
