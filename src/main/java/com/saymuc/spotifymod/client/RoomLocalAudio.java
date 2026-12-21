package com.saymuc.spotifymod.client;

import javax.sound.sampled.*;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Independent, user-supplied PCM WAV source. No extraction, fetching or transmission of Spotify audio.
 * One bounded local file/clip, latest-wins worker, playback and seeks off the Minecraft thread. */
final class RoomLocalAudio {
    enum State { IDLE, LOADING, READY, MISSING, INVALID, UNAVAILABLE }
    static final long MAX_BYTES=64L*1024*1024;
    record Target(String uri,long duration,long position,boolean playing,long sequence,long receivedMs,int volume){}
    interface Voice extends AutoCloseable {
        long position();
        long duration();
        boolean playing();
        void seek(long ms);
        void play(boolean on);
        void volume(int percent);
        void close();
    }
    interface Factory { Voice open(Path path,long expectedDuration)throws Exception; }
    private final Path root;
    private final Factory factory;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"spotify-room-local-audio");t.setDaemon(true);return t;});
    private final AtomicReference<Target> pending=new AtomicReference<>();
    private final AtomicBoolean scheduled=new AtomicBoolean();
    private volatile State state=State.IDLE;
    private Voice voice;
    private String uri="";
    private long sequence=-1,retryAt;
    RoomLocalAudio(Path root){this(root,RoomLocalAudio::openClip);}
    RoomLocalAudio(Path root,Factory factory){this.root=root;this.factory=factory;}
    static Path path(Path root,String uri){
        if(uri==null||!uri.matches("spotify:track:[0-9A-Za-z]{22}"))throw new IllegalArgumentException("Faixa inválida");
        return root.resolve(uri.substring("spotify:track:".length())+".wav");
    }
    Path path(String uri){return path(root,uri);}
    State state(){return state;}
    void sync(Target t){
        pending.set(t);schedule();
    }
    void stop(){sync(new Target("",0,0,false,-1,0,0));}
    private void schedule(){
        if(!scheduled.compareAndSet(false,true))return;
        try{worker.execute(()->{
            try{
                Target t;
                while((t=pending.getAndSet(null))!=null)apply(t,System.nanoTime()/1_000_000);
            }finally{scheduled.set(false);if(pending.get()!=null)schedule();}
        });}catch(RejectedExecutionException ignored){scheduled.set(false);}
    }
    void shutdown(){stop();worker.shutdown();}
    /** Worker-only, also exercised with a fake output device. */
    void apply(Target t,long now){
        if(t.uri().isEmpty()){release();uri="";sequence=-1;state=State.IDLE;return;}
        if(!t.uri().equals(uri)){release();uri=t.uri();sequence=-1;retryAt=0;}
        if(voice==null){
            if(now<retryAt)return;
            retryAt=now+5000;
            Path file;
            try{file=path(uri);}catch(IllegalArgumentException e){state=State.INVALID;return;}
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)){state=State.MISSING;return;}
            state=State.LOADING;
            try{voice=factory.open(file,t.duration());}
            catch(IllegalArgumentException|UnsupportedAudioFileException e){release();state=State.INVALID;return;}
            catch(Exception e){release();state=State.UNAVAILABLE;return;}
        }
        // A newer track/stop queued during file load must never start stale audio.
        Target newer=pending.get();
        if(newer!=null&&!newer.uri().equals(t.uri())){release();uri="";state=State.IDLE;return;}
        try{
            long desired=Math.max(0,Math.min(voice.duration(),t.position()+(t.playing()?Math.max(0,now-t.receivedMs()):0)));
            if(sequence!=t.sequence()||Math.abs(desired-voice.position())>(t.playing()&&!voice.playing()?150:750))voice.seek(desired);
            sequence=t.sequence();
            voice.volume(VolumeSteps.clamp(t.volume()));
            voice.play(t.playing()&&t.volume()>0&&desired<voice.duration());
            state=State.READY;
        }catch(RuntimeException e){release();retryAt=now+5000;state=State.UNAVAILABLE;}
    }
    private void release(){if(voice!=null){try{voice.close();}catch(RuntimeException ignored){}voice=null;}}
    /** Validate before allocating mixer buffers. PCM signed 16-bit, mono/stereo, 44.1 or 48 kHz. */
    static AudioInputStream validated(Path file,long expectedDuration)throws Exception{
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>MAX_BYTES)throw new IllegalArgumentException("WAV too large");
        AudioFileFormat format=AudioSystem.getAudioFileFormat(file.toFile());
        if(!AudioFileFormat.Type.WAVE.equals(format.getType()))throw new IllegalArgumentException("Only WAV");
        AudioInputStream in=AudioSystem.getAudioInputStream(file.toFile());
        boolean good=false;
        try{
            AudioFormat f=in.getFormat();long frames=in.getFrameLength();
            if(!AudioFormat.Encoding.PCM_SIGNED.equals(f.getEncoding())||f.getSampleSizeInBits()!=16||
                (f.getChannels()!=1&&f.getChannels()!=2)||f.getFrameSize()!=f.getChannels()*2||
                (f.getSampleRate()!=44100&&f.getSampleRate()!=48000)||f.isBigEndian()||frames<=0||
                frames>MAX_BYTES/f.getFrameSize())throw new IllegalArgumentException("Unsupported PCM");
            long actual=Math.round(frames*1000.0/f.getSampleRate());
            if(expectedDuration<1000||Math.abs(actual-expectedDuration)>Math.min(5000,Math.max(1500,expectedDuration/100)))
                throw new IllegalArgumentException("Duration differs from room recording");
            good=true;return in;
        }finally{if(!good)in.close();}
    }
    private static Voice openClip(Path file,long expected)throws Exception{
        // Reject malformed files before touching the sound device; report device failures separately.
        try(AudioInputStream in=validated(file,expected)){
            Clip clip;
            try{clip=AudioSystem.getClip();}
            catch(IllegalArgumentException e){throw new LineUnavailableException("No compatible output mixer");}
            boolean ok=false;
            try{
            clip.open(in);
            if(!clip.isControlSupported(FloatControl.Type.MASTER_GAIN))throw new LineUnavailableException("Mixer has no volume control");
            FloatControl gain=(FloatControl)clip.getControl(FloatControl.Type.MASTER_GAIN);ok=true;
            return new Voice(){
                public long position(){return clip.getMicrosecondPosition()/1000;}
                public long duration(){return clip.getMicrosecondLength()/1000;}
                public boolean playing(){return clip.isRunning();}
                public void seek(long ms){clip.setMicrosecondPosition(Math.max(0,Math.min(clip.getMicrosecondLength(),ms*1000)));}
                public void play(boolean on){if(on&&!clip.isRunning())clip.start();else if(!on&&clip.isRunning())clip.stop();}
                public void volume(int p){float db=p==0?gain.getMinimum():(float)(20*Math.log10(p/100.0));gain.setValue(Math.max(gain.getMinimum(),Math.min(gain.getMaximum(),db)));
                    if(clip.isControlSupported(BooleanControl.Type.MUTE))((BooleanControl)clip.getControl(BooleanControl.Type.MUTE)).setValue(p==0);}
                public void close(){clip.stop();clip.close();}
            };
            }finally{if(!ok)clip.close();}
        }
    }
}
