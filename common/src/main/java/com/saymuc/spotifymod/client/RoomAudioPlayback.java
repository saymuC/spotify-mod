package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.LongSupplier;

/** Incremental decode: one stream, one small PCM buffer, no file or track-sized cache.
 * One latest-wins worker; network/decoder/mixer and cancellation never run on the render thread. */
final class RoomAudioPlayback {
    enum State { IDLE, BUFFERING, READY, RETRYING, UNAVAILABLE }
    record Target(UUID entry,Track track,long position,boolean playing,long sequence,long receivedMs,int volume){
        long desired(long now){return Math.max(0,Math.min(track.durationMs(),position+(playing?Math.max(0,now-receivedMs):0)));}
        boolean audible(){return playing&&volume>0&&position<track.durationMs();}
        boolean sameRun(Target other){
            // Pause/resume/volume keep the timeline continuous and reuse the open stream; only a
            // real jump (seek, new track) restarts. A seek smaller than the drift window may lag.
            if(other==null||!entry.equals(other.entry)||!track.equals(other.track))return false;
            long delta=position-other.position;
            // A pause report drops the projected elapsed time (position -> frozen anchor), so the
            // position can look like it moved backward by however long a stale snapshot was held.
            // That is not a seek; only a large forward jump is.
            if(!playing&&other.playing)return delta<=1800;
            return delta>=-200&&delta<=1800;
        }
    }
    record Frame(short[] samples,int count,int rate,int channels){
        Frame{
            if(samples==null||count<=0||count>samples.length||count>4608||rate<8000||rate>48000||(channels!=1&&channels!=2)||count%channels!=0)
                throw new IllegalArgumentException("PCM inválido");
        }
        double duration(){return count*1000.0/(rate*channels);}
    }
    record Opened(Decoder decoder,long startMs){}
    // pause() lets a source decoder suspend its own stall watchdog while the mixer is parked,
    // so a long host pause does not look like a stalled download and close the stream.
    interface Decoder extends AutoCloseable{Frame next()throws Exception;default void pause(boolean paused){}void close();}
    interface Output extends AutoCloseable{
        void write(Frame frame,int volume)throws Exception;
        long queuedMs();
        void pause(boolean paused);
        void flush();
        void close();
    }
    interface DecoderFactory{Opened open(Target target,long position)throws Exception;}
    interface OutputFactory{Output open(Frame frame)throws Exception;}
    private record Request(Target target,long generation){}
    private static final int MAX_ATTEMPTS=3;
    private final DecoderFactory decoders;private final OutputFactory outputs;private final LongSupplier clock;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"room-audio");t.setDaemon(true);return t;});
    private final ExecutorService canceller=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"room-audio-cancel");t.setDaemon(true);return t;});
    private final AtomicReference<Request> desired=new AtomicReference<>(new Request(null,0));
    private final AtomicReference<Live> live=new AtomicReference<>();
    private final AtomicBoolean scheduled=new AtomicBoolean(),cancelScheduled=new AtomicBoolean(),closed=new AtomicBoolean();
    private volatile State state=State.IDLE;
    private volatile long bufferedPosition,handled=-1;
    private static final class Live implements AutoCloseable{
        final long generation;
        final AtomicReference<Decoder> decoder=new AtomicReference<>();
        final AtomicReference<Output> output=new AtomicReference<>();
        final AtomicBoolean closed=new AtomicBoolean();
        Live(long generation){this.generation=generation;}
        void attach(Decoder d){decoder.set(d);if(closed.get())closeParts();}
        void attach(Output o){output.set(o);if(closed.get())closeParts();}
        private void closeParts(){
            Output o=output.getAndSet(null);if(o!=null)try{o.close();}catch(RuntimeException ignored){}
            Decoder d=decoder.getAndSet(null);if(d!=null)try{d.close();}catch(RuntimeException ignored){}
        }
        public void close(){closed.set(true);closeParts();}
    }
    RoomAudioPlayback(DecoderFactory decoders,OutputFactory outputs){this(decoders,outputs,()->System.nanoTime()/1_000_000);}
    RoomAudioPlayback(DecoderFactory decoders,OutputFactory outputs,LongSupplier clock){this.decoders=decoders;this.outputs=outputs;this.clock=clock;}
    State state(){return state;}
    long position(){return bufferedPosition;}
    void sync(Target target){
        if(closed.get())return;
        Request old=desired.getAndUpdate(r->new Request(target,
            (target==null?r.target()==null:target.sameRun(r.target()))?r.generation():r.generation()+1));
        if(old.generation()!=desired.get().generation())cancelStale();
        if(handled!=desired.get().generation())schedule();
    }
    void retry(){
        if(closed.get()||state!=State.UNAVAILABLE||desired.get().target()==null)return;
        state=State.BUFFERING;desired.updateAndGet(r->new Request(r.target(),r.generation()+1));cancelStale();schedule();
    }
    void stop(){sync(null);}
    void shutdown(){stop();closed.set(true);cancelStale();worker.shutdownNow();canceller.shutdown();}
    private void cancelStale(){
        Live current=live.get();
        if(current==null||current.generation==desired.get().generation()||!cancelScheduled.compareAndSet(false,true))return;
        try{canceller.execute(()->{
            try{
                Live old=live.get();if(old!=null&&(closed.get()||old.generation!=desired.get().generation()))old.close();
            }finally{cancelScheduled.set(false);Live next=live.get();if(next!=null&&!next.closed.get()&&next.generation!=desired.get().generation())cancelStale();}
        });}catch(RejectedExecutionException ignored){cancelScheduled.set(false);}
    }
    private void schedule(){
        if(closed.get()||!scheduled.compareAndSet(false,true))return;
        try{worker.execute(()->{
            try{run();}
            finally{scheduled.set(false);if(!closed.get()&&handled!=desired.get().generation())schedule();}
        });}catch(RejectedExecutionException ignored){scheduled.set(false);}
    }
    private boolean current(long generation){return !closed.get()&&desired.get().generation()==generation&&!Thread.currentThread().isInterrupted();}
    private void run(){
        while(!closed.get()){
            Request req=desired.get();long generation=req.generation();handled=generation;Target target=req.target();
            if(target==null){state=State.IDLE;bufferedPosition=0;return;}
            if(!target.audible()){
                // Paused (or muted): hold the worker and reuse the stream on resume instead of
                // reopening. A jump ends the wait through the generation check.
                state=State.READY;bufferedPosition=target.desired(clock.getAsLong());
                try{while(current(generation)&&!desired.get().target().audible())waitBriefly();}
                catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                if(!current(generation))return;
                continue;
            }
            for(int attempt=0;attempt<MAX_ATTEMPTS&&current(generation);attempt++){
                try{state=State.BUFFERING;play(generation);break;}
                catch(Exception failure){
                    if(!current(generation))break;
                    if(failure instanceof Unavailable||attempt==MAX_ATTEMPTS-1){
                        com.saymuc.spotifymod.report.ReportDiagnostics.recordQuiet(com.saymuc.spotifymod.report.ReportPayload.Event.ROOM_AUDIO,failure);
                        state=State.UNAVAILABLE;break;
                    }
                    state=State.RETRYING;long retry=clock.getAsLong()+(2000L<<attempt);
                    try{while(current(generation)&&clock.getAsLong()<retry)waitBriefly();}
                    catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                }
            }
            if(current(generation))return;
        }
    }
    private void play(long generation)throws Exception{
        // Resync by reopening at the requested timeline (the provider may return an earlier
        // frame). Never infer MP3 byte offsets from time; variable bitrates make that unsafe.
        int driftRestarts=0;
        while(current(generation)){
            Target opening=desired.get().target();long requested=opening.desired(clock.getAsLong());
            if(requested>=opening.track().durationMs()){state=State.READY;return;}
            Live stream=new Live(generation);live.set(stream);
            boolean resync=false;
            try{
                Opened opened=decoders.open(opening,requested);
                if(opened==null||opened.decoder()==null)throw new IOException("Áudio vazio");
                Decoder decoder=opened.decoder();stream.attach(decoder);
                if(!current(generation))return;
                if(opened.startMs()<0||opened.startMs()>requested)throw new Unavailable("Posição inválida");
                double position=opened.startMs();Output output=null;
                long deadline=clock.getAsLong()+25_000;boolean seeking=true;
                while(current(generation)){
                    Target t=desired.get().target();long now=clock.getAsLong(),target=t.desired(now);
                    long audible=Math.max(0,Math.round(position)-(output==null?0:output.queuedMs()));
                    bufferedPosition=audible;
                    if(!t.audible()){
                        // Pause in place: stop the line and keep the decoder for an instant resume.
                        if(output!=null)output.pause(true);
                        decoder.pause(true);
                        state=State.READY;
                        while(current(generation)&&!desired.get().target().audible())waitBriefly();
                        if(!current(generation))return;
                        decoder.pause(false);
                        if(output!=null)output.pause(false);
                        continue;
                    }
                    if(target>=t.track().durationMs()){state=State.READY;return;}
                    if(!seeking&&Math.abs(target-audible)>1800){
                        if(++driftRestarts>2)throw new IOException("Sincronização indisponível");
                        resync=true;break;
                    }
                    if(seeking&&now>deadline)throw new IOException("Tempo de sincronização esgotado");
                    Frame frame=decoder.next();
                    if(!current(generation))return;
                    if(frame==null){
                        if(position+2000<t.track().durationMs())throw new IOException("Áudio incompleto");
                        if(output!=null)while(current(generation)&&output.queuedMs()>0)waitBriefly();
                        state=State.READY;return;
                    }
                    Target latest=desired.get().target();target=latest.desired(clock.getAsLong());
                    if(seeking&&position+frame.duration()<target-100){position+=frame.duration();continue;}
                    seeking=false;
                    // A network stall can move the room timeline past the decoded frame.
                    if(target-position>1800){if(++driftRestarts>2)throw new IOException("Sincronização indisponível");resync=true;break;}
                    if(output==null){output=outputs.open(frame);stream.attach(output);}
                    if(!current(generation))return;
                    latest=desired.get().target();
                    if(!latest.audible()){
                        // Race guard: a pause/mute landed after the frame was read; park without
                        // closing, exactly like the top-of-loop case.
                        if(output!=null)output.pause(true);
                        decoder.pause(true);
                        state=State.READY;
                        while(current(generation)&&!desired.get().target().audible())waitBriefly();
                        if(!current(generation))return;
                        decoder.pause(false);
                        if(output!=null)output.pause(false);
                        continue;
                    }
                    output.pause(false);output.write(frame,VolumeSteps.clamp(latest.volume()));position+=frame.duration();
                    state=State.READY;
                }
            }finally{stream.close();live.compareAndSet(stream,null);}
            if(!resync)return;
            state=State.BUFFERING;
        }
    }
    static final class Unavailable extends IOException{Unavailable(String message){super(message);}}
    private static void waitBriefly()throws InterruptedException{Thread.sleep(20);}
}
