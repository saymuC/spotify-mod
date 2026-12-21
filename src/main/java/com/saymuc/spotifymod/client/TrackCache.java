package com.saymuc.spotifymod.client;

import java.util.LinkedHashMap;
import java.util.HashMap;

/** Bounded, session-scoped lyric cache. In-flight requests are deduplicated by URI. */
final class TrackCache<T> {
    static final long TTL=300_000_000_000L, FAILURE_TTL=30_000_000_000L;
    static final int MAX_ENTRIES=32, MAX_PENDING=2;
    record Ticket(String uri,long epoch,long id) {}
    private record Entry<T>(T value,long expires) {}
    private final LinkedHashMap<String,Entry<T>> entries=new LinkedHashMap<>(16,.75f,true);
    private final HashMap<String,Ticket> pending=new HashMap<>();
    private long epoch,sequence;
    synchronized T get(String uri,long now) {
        expire(now);var e=entries.get(uri);return e==null?null:e.value();
    }
    synchronized Ticket begin(String uri,long now) {
        expire(now);
        if(uri==null||uri.isEmpty()||entries.containsKey(uri)||pending.containsKey(uri)||pending.size()>=MAX_PENDING)return null;
        var t=new Ticket(uri,epoch,++sequence);pending.put(uri,t);return t;
    }
    synchronized boolean complete(Ticket t,T value,boolean failed,long now) {
        if(t.epoch()!=epoch||!t.equals(pending.get(t.uri())))return false;
        pending.remove(t.uri());entries.put(t.uri(),new Entry<>(value,now+(failed?FAILURE_TTL:TTL)));
        while(entries.size()>MAX_ENTRIES)entries.remove(entries.keySet().iterator().next());
        return true;
    }
    synchronized void cancel(Ticket t){if(t.equals(pending.get(t.uri())))pending.remove(t.uri());}
    synchronized void expire(long now){entries.values().removeIf(e->now-e.expires()>=0);}
    synchronized void clear(){entries.clear();pending.clear();epoch++;}
}
