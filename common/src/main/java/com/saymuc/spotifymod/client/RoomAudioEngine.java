package com.saymuc.spotifymod.client;

import java.io.*;
import java.util.concurrent.atomic.*;

/** Decoder selection shares the same PCM contract for every client version. Extracted
 * containers go straight to FFmpeg; native MP3 retains its lightweight primary codec. */
final class RoomAudioEngine {
    interface Codec { RoomAudioPlayback.Decoder decode(InputStream media)throws IOException; }
    private final RoomAudioSource source;
    private final Codec primary,fallback;
    RoomAudioEngine(RoomAudioSource source,Codec primary,Codec fallback){
        this.source=source;this.primary=primary;this.fallback=fallback;
    }
    /** The media owner travels with its decoder, including during cancellation. */
    private static final class Session {
        final RoomAudioSource.Media media;
        final RoomAudioPlayback.Decoder decoder;
        final AtomicBoolean closed=new AtomicBoolean();
        Session(RoomAudioSource.Media media,RoomAudioPlayback.Decoder decoder){this.media=media;this.decoder=decoder;}
        void close(){
            if(!closed.compareAndSet(false,true))return;
            try{decoder.close();}finally{try{media.close();}catch(IOException ignored){}}
        }
    }
    private Session session(RoomAudioSource.Media media,Codec codec)throws IOException{
        try{
            var decoder=codec.decode(media.input());
            if(decoder==null)throw new IOException("Decoder indisponível");
            return new Session(media,decoder);
        }
        catch(IOException|RuntimeException e){try{media.close();}catch(IOException close){e.addSuppressed(close);}throw e;}
    }
    private Session reopen(RoomAudioPlayback.Target target,long position,long start)throws IOException{
        var retry=source.open(target.track(),position);
        if(retry.startMs()!=start){
            try{retry.close();}catch(IOException ignored){}
            throw new RoomAudioPlayback.Unavailable("Posição de fallback incompatível");
        }
        return session(retry,fallback);
    }
    RoomAudioPlayback.Opened open(RoomAudioPlayback.Target target,long position)throws IOException{
        var initial=source.open(target.track(),position);
        long start=initial.startMs();
        Session decoder;
        boolean container=initial.requiresContainerDecoder()&&fallback!=null;
        boolean alreadySwitched=container;
        try{decoder=session(initial,container?fallback:primary);}
        catch(IOException|RuntimeException failure){
            if(container||fallback==null||failure instanceof RoomAudioPlayback.Unavailable)throw failure;
            try{decoder=reopen(target,position,start);alreadySwitched=true;}
            catch(IOException|RuntimeException retry){failure.addSuppressed(retry);throw failure;}
        }
        final Session initialDecoder=decoder;
        final boolean initialFallback=alreadySwitched;
        return new RoomAudioPlayback.Opened(new RoomAudioPlayback.Decoder(){
            final AtomicReference<Session> active=new AtomicReference<>(initialDecoder);
            final AtomicBoolean closed=new AtomicBoolean();
            boolean emitted,switched=initialFallback;
            @Override public RoomAudioPlayback.Frame next()throws Exception{
                if(closed.get())return null;
                var current=active.get();if(current==null)return null;
                Exception original;
                try{
                    var frame=current.decoder.next();
                    if(frame!=null){emitted=true;return frame;}
                    if(emitted||switched)return null;
                    original=new IOException("Áudio sem frames");
                }catch(Exception e){if(emitted||switched||e instanceof RoomAudioPlayback.Unavailable||closed.get())throw e;original=e;}
                if(closed.get())return null;
                if(emitted||switched||fallback==null)throw original;
                switched=true;
                if(active.compareAndSet(current,null))current.close();
                if(closed.get())return null;
                Session next;
                try{
                    next=reopen(target,position,start);
                }catch(Exception failure){original.addSuppressed(failure);throw original;}
                active.set(next);
                if(closed.get()){var pending=active.getAndSet(null);if(pending!=null)pending.close();return null;}
                var frame=next.decoder.next();if(frame!=null)emitted=true;return frame;
            }
            @Override public void pause(boolean paused){
                var current=active.get();if(current!=null)current.decoder.pause(paused);
            }
            @Override public void close(){
                if(closed.compareAndSet(false,true)){
                    var current=active.getAndSet(null);if(current!=null)current.close();
                }
            }
        },start);
    }
}


