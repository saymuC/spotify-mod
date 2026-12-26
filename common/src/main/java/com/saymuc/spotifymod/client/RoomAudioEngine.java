package com.saymuc.spotifymod.client;

import java.io.*;
import java.util.concurrent.atomic.*;

/** Decoder selection shares the same PCM contract for every client version. FFmpeg is used
 * only on an initial decoder failure, never for source resolution or after a frame was emitted. */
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
    RoomAudioPlayback.Opened open(RoomAudioPlayback.Target target,long position)throws IOException{
        var initial=source.open(target.track(),position);
        long start=initial.startMs();
        Session decoder=session(initial,primary);
        return new RoomAudioPlayback.Opened(new RoomAudioPlayback.Decoder(){
            final AtomicReference<Session> active=new AtomicReference<>(decoder);
            final AtomicBoolean closed=new AtomicBoolean();
            boolean emitted,switched;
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
                    var retry=source.open(target.track(),position);
                    if(retry.startMs()!=start){
                        try{retry.close();}catch(IOException ignored){}
                        throw new RoomAudioPlayback.Unavailable("Posição de fallback incompatível");
                    }
                    next=session(retry,fallback);
                }catch(Exception failure){original.addSuppressed(failure);throw original;}
                active.set(next);
                if(closed.get()){var pending=active.getAndSet(null);if(pending!=null)pending.close();return null;}
                var frame=next.decoder.next();if(frame!=null)emitted=true;return frame;
            }
            @Override public void close(){
                if(closed.compareAndSet(false,true)){
                    var current=active.getAndSet(null);if(current!=null)current.close();
                }
            }
        },start);
    }
}
