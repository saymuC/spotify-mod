package com.saymuc.spotifymod.report;

import java.util.*;

/** Bounded abuse budgets. The server uses the direct peer address, never arbitrary forwarded headers. */
public final class ReportRateGate {
    private static final long TEN_MIN=600_000L, DAY=86_400_000L;
    private static final int MAX_SOURCES=256;
    private final Deque<Long> global=new ArrayDeque<>();
    private final Map<String,Deque<Long>> sources=new HashMap<>();
    public synchronized boolean allow(String source,long now){
        expire(global,now,DAY);
        for(Iterator<Deque<Long>> it=sources.values().iterator();it.hasNext();){
            Deque<Long> q=it.next();expire(q,now,TEN_MIN);if(q.isEmpty())it.remove();
        }
        if(global.size()>=60)return false;
        int recent=0;for(long timestamp:global)if(now-timestamp<TEN_MIN)recent++;
        if(recent>=12)return false;
        Deque<Long> sourceEvents=sources.get(source);
        if(sourceEvents==null){if(sources.size()>=MAX_SOURCES)return false;sourceEvents=new ArrayDeque<>();sources.put(source,sourceEvents);}
        if(sourceEvents.size()>=3||!sourceEvents.isEmpty()&&now-sourceEvents.peekLast()<ReportSendGate.COOLDOWN_MS)return false;
        sourceEvents.addLast(now);global.addLast(now);return true;
    }
    private static void expire(Deque<Long> q,long now,long duration){while(!q.isEmpty()&&now-q.peekFirst()>=duration)q.removeFirst();}
}
