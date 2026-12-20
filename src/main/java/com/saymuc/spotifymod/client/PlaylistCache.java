package com.saymuc.spotifymod.client;

import java.util.Iterator;
import java.util.LinkedHashMap;

/** Successful playlist metadata only. Bounded in RAM; expires by absolute age, not access time. */
final class PlaylistCache {
    static final long TTL_NANOS = 180_000_000_000L;
    static final int MAX_ENTRIES=24, MAX_ITEMS=12_000;
    private record Entry(LookupResult<SearchItem> result,long created) {}
    private final LinkedHashMap<String,Entry> entries = new LinkedHashMap<>(16,.75f,true);
    private int items;
    private long epoch;

    synchronized long epoch(){return epoch;}
    synchronized LookupResult<SearchItem> get(String key,long now) {
        expire(now);
        var entry=entries.get(key);
        return entry==null?null:entry.result();
    }
    synchronized void put(String key,LookupResult<SearchItem> result,long now,long expectedEpoch) {
        if(expectedEpoch!=epoch||result.status()!=LookupResult.Status.SUCCESS||result.items().size()>MAX_ITEMS)return;
        expire(now);
        var old=entries.remove(key);if(old!=null)items-=old.result().items().size();
        entries.put(key,new Entry(result,now));items+=result.items().size();
        var iterator=entries.entrySet().iterator();
        while(entries.size()>MAX_ENTRIES||items>MAX_ITEMS) {
            items-=iterator.next().getValue().result().items().size();iterator.remove();
        }
    }
    synchronized void expire(long now) {
        if(entries.isEmpty())return;
        Iterator<Entry> iterator=entries.values().iterator();
        while(iterator.hasNext()) {
            var entry=iterator.next();
            if(now-entry.created()>=TTL_NANOS){items-=entry.result().items().size();iterator.remove();}
        }
    }
    synchronized void clear(){entries.clear();items=0;epoch++;}
}
