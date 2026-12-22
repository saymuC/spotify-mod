package com.saymuc.spotifymod.client;

import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.LongSupplier;

/** One independent stream at a time, no disk writes, no PCM cache. All network, decoding
 * and mixer work happen on a daemon worker. The newest room timestamp always wins. */
final class AudiusPlayback {
    enum State { IDLE, BUFFERING, READY, RETRYING, UNAVAILABLE }
    record Target(String uri,long duration,long position,boolean playing,long sequence,long receivedMs,int volume){
        long desired(long now){return Math.max(0,Math.min(duration,position+(playing?Math.max(0,now-receivedMs):0)));}
    }
    record Frame(short[] samples,int count,int rate,int channels){
        Frame{
            if(samples==null||count<=0||count>samples.length||count>4608||rate<8000||rate>48000||(channels!=1&&channels!=2)||count%channels!=0)
                throw new IllegalArgumentException("Formato MP3 inválido");
        }
        double duration(){return count*1000.0/(rate*channels);}
    }
    interface Decoder extends AutoCloseable{Frame next()throws Exception;void close();}
    interface Output extends AutoCloseable{
        void write(Frame frame,int volume)throws Exception;
        long queuedMs();
        void pause(boolean paused);
        void flush();
        void close();
    }
    interface DecoderFactory{Decoder open(String uri)throws Exception;}
    interface OutputFactory{Output open(Frame frame)throws Exception;}
    private record Request(Target target,long generation){}
    private static final int MAX_ATTEMPTS=3;
    private static final Target EMPTY=new Target("",0,0,false,0,0,0);
    private final DecoderFactory decoders;private final OutputFactory outputs;private final LongSupplier clock;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"audius-room-audio");t.setDaemon(true);return t;});
    private final AtomicReference<Request> desired=new AtomicReference<>(new Request(EMPTY,0));
    private final AtomicBoolean scheduled=new AtomicBoolean(),closed=new AtomicBoolean();
    private volatile State state=State.IDLE;
    private volatile long bufferedPosition;
    private volatile long handled=-1;
    AudiusPlayback(DecoderFactory decoders,OutputFactory outputs){this(decoders,outputs,()->System.nanoTime()/1_000_000);}
    AudiusPlayback(DecoderFactory decoders,OutputFactory outputs,LongSupplier clock){this.decoders=decoders;this.outputs=outputs;this.clock=clock;}
    State state(){return state;}
    long position(){return bufferedPosition;}
    void sync(Target target){
        if(closed.get())return;
        desired.updateAndGet(old->new Request(target,old.target().uri().equals(target.uri())?old.generation():old.generation()+1));if(handled!=desired.get().generation())schedule();
    }
    void retry(){
        if(closed.get()||state!=State.UNAVAILABLE||desired.get().target().uri().isEmpty())return;
        state=State.BUFFERING;
        desired.updateAndGet(old->new Request(old.target(),old.generation()+1));schedule();
    }
    void stop(){sync(EMPTY);}
    void shutdown(){stop();closed.set(true);worker.shutdownNow();}
    private void schedule(){
        if(closed.get()||!scheduled.compareAndSet(false,true))return;
        try{worker.execute(()->{
            try{run();}
            finally{
                scheduled.set(false);
                if(!closed.get()&&handled!=desired.get().generation())schedule();
            }
        });}catch(RejectedExecutionException ignored){scheduled.set(false);}
    }
    private boolean current(long generation){return !closed.get()&&desired.get().generation()==generation&&!Thread.currentThread().isInterrupted();}
    private void run(){
        while(!closed.get()){
            Request request=desired.get();long generation=request.generation();handled=generation;
            if(request.target().uri().isEmpty()){state=State.IDLE;bufferedPosition=0;return;}
            for(int attempt=0;attempt<MAX_ATTEMPTS&&current(generation);attempt++){
                try{
                    state=State.BUFFERING;
                    play(generation,request.target().uri());
                    break;
                }catch(Exception failure){
                    if(!current(generation))break;
                    // Terminal access restrictions must never be retried or bypassed.
                    if(failure instanceof Unavailable||attempt==MAX_ATTEMPTS-1){state=State.UNAVAILABLE;break;}
                    state=State.RETRYING;
                    long retry=clock.getAsLong()+(5000L<<attempt);
                    try{while(current(generation)&&clock.getAsLong()<retry)waitBriefly();}
                    catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                }
            }
            if(current(generation))return;
        }
    }
    private void play(long generation,String uri)throws Exception{
        // Backward seek reopens the authorized stream; forward seeks decode and discard.
        // Each restart is guarded by the new room target, never by a guessed byte offset.
        while(current(generation)){
            Target original=desired.get().target();
            if(!original.playing()||original.volume()==0||original.desired(clock.getAsLong())>=original.duration()){
                state=State.READY;bufferedPosition=original.desired(clock.getAsLong());waitBriefly();continue;
            }
            boolean restart=false;
            try(Decoder decoder=decoders.open(uri)){
                Output output=null;
                double position=0;
                long deadline=clock.getAsLong()+25_000;
                boolean seeking=true;long lastSequence=-1;
                try{
                    while(current(generation)){
                        Target t=desired.get().target();long now=clock.getAsLong(),target=t.desired(now);
                        long audible=Math.max(0,Math.round(position)-(output==null?0:output.queuedMs()));
                        bufferedPosition=audible;
                        if(!t.playing()||t.volume()==0||target>=t.duration()){
                            if(output!=null){output.pause(true);if(t.volume()==0){output.flush();seeking=true;}}
                            state=State.READY;deadline=now+25_000;waitBriefly();continue;
                        }
                        long tolerance=lastSequence!=-1&&lastSequence!=t.sequence()?250:1800;lastSequence=t.sequence();
                        if(target+tolerance<audible){restart=true;break;}
                        if(target-audible>tolerance&&!seeking){
                            if(output!=null){output.pause(true);output.flush();}
                            state=State.BUFFERING;seeking=true;deadline=now+25_000;
                        }
                        if(seeking&&now>deadline)throw new java.io.IOException("Tempo de sincronização esgotado");
                        Frame f=decoder.next();
                        if(f==null){
                            if(target+2000<t.duration())throw new java.io.IOException("Stream terminou antes da faixa");
                            if(output!=null){while(current(generation)&&output.queuedMs()>0){Target end=desired.get().target();output.pause(!end.playing()||end.volume()==0);if(end.desired(clock.getAsLong())+1800<position)break;waitBriefly();}}
                            while(current(generation)){
                                Target end=desired.get().target();
                                if(end.desired(clock.getAsLong())+1800<position){restart=true;break;}
                                state=State.READY;waitBriefly();
                            }
                            break;
                        }
                        if(!current(generation))break;
                        Target latest=desired.get().target();
                        target=latest.desired(clock.getAsLong());
                        if(latest.sequence()!=t.sequence()&&target+1800<position){restart=true;break;}
                        if(seeking&&position+f.duration()<target-100){position+=f.duration();continue;}
                        if(seeking){seeking=false;if(output!=null)output.flush();}
                        if(output==null)output=outputs.open(f);
                        // Recheck after network/decoder work. A pause or new track cannot enqueue
                        // stale audio after the latest state has arrived.
                        if(!current(generation))break;
                        latest=desired.get().target();
                        if(!latest.playing()||latest.volume()==0){if(output!=null){output.pause(true);output.flush();}position+=f.duration();seeking=true;deadline=clock.getAsLong()+25_000;continue;}
                        output.pause(false);
                        output.write(f,VolumeSteps.clamp(latest.volume()));position+=f.duration();
                        state=State.READY;
                    }
                }finally{if(output!=null)output.close();}
            }
            if(!restart)return;
        }
    }
    static final class Unavailable extends java.io.IOException{Unavailable(String message){super(message);}}
    private static void waitBriefly()throws InterruptedException{Thread.sleep(25);}
}
