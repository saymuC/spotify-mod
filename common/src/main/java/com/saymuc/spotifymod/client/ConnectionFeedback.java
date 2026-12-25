package com.saymuc.spotifymod.client;

import java.util.ArrayDeque;

/** Session-scoped connection notifications; repeated native drop callbacks never spam the HUD. */
final class ConnectionFeedback {
    enum Event { CONNECTING, RETRYING, CONNECTED, FAILED, RECONNECTING, STILL_RECONNECTING, RESTORED }
    private static final long LONG_OUTAGE=45_000_000_000L;
    private final ArrayDeque<Event> queue=new ArrayDeque<>();
    private long generation, droppedAt;
    private Event phase;
    private boolean longReported;
    synchronized void reset(long generation){this.generation=generation;queue.clear();phase=null;longReported=false;}
    synchronized void publish(long generation,Event event,long now){
        if(this.generation!=generation||phase==event)return;
        if(event==Event.CONNECTED&&(phase==Event.RECONNECTING||phase==Event.STILL_RECONNECTING||phase==Event.RESTORED))return;
        if(event==Event.RECONNECTING){
            if(phase==Event.RECONNECTING||phase==Event.STILL_RECONNECTING)return;
            droppedAt=now;longReported=false;
        }
        if(event==Event.RESTORED&&phase!=Event.RECONNECTING&&phase!=Event.STILL_RECONNECTING)return;
        phase=event;
        if(queue.size()>=6)queue.removeFirst();
        queue.addLast(event);
    }
    synchronized Event poll(long generation,long now){
        if(this.generation!=generation)return null;
        if(phase==Event.RECONNECTING&&!longReported&&now-droppedAt>=LONG_OUTAGE){
            longReported=true;publish(generation,Event.STILL_RECONNECTING,now);
        }
        return queue.pollFirst();
    }
}
