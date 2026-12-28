package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

public final class RoomAudioPlaybackChecks {
    private static final Track FIRST=new Track("spotify:track:0000000000000000000001","Synthetic","Artist","",180000);
    private static final Track SECOND=new Track("spotify:track:0000000000000000000002","Other","Artist","",180000);
    private static final UUID A=UUID.fromString("00000000-0000-0000-0000-000000000001"),B=UUID.fromString("00000000-0000-0000-0000-000000000002");
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
    static void await(BooleanSupplier condition,String label)throws Exception{
        long end=System.nanoTime()+5_000_000_000L;
        while(!condition.getAsBoolean()&&System.nanoTime()<end)Thread.sleep(5);
        check(condition.getAsBoolean(),label);
    }
    static RoomAudioPlayback.Target target(Track track,long pos,boolean playing,long seq,int volume,long now){
        return new RoomAudioPlayback.Target(track.equals(FIRST)?A:B,track,pos,playing,seq,now,volume);
    }
    static final class Fixture{
        final AtomicInteger opens=new AtomicInteger(),closes=new AtomicInteger(),writes=new AtomicInteger(),volume=new AtomicInteger(-1),sample=new AtomicInteger();
        final AtomicLong now=new AtomicLong(1000),start=new AtomicLong();
        final AtomicBoolean parked=new AtomicBoolean();
        RoomAudioPlayback.Opened open(RoomAudioPlayback.Target t,long position){
            opens.incrementAndGet();start.set(position);
            short[] pcm=new short[800];java.util.Arrays.fill(pcm,(short)(t.track().equals(FIRST)?1234:5678));
            return new RoomAudioPlayback.Opened(new RoomAudioPlayback.Decoder(){
                public RoomAudioPlayback.Frame next(){return new RoomAudioPlayback.Frame(pcm,800,8000,1);}
                public void pause(boolean value){parked.set(value);}
                public void close(){closes.incrementAndGet();}
            },position);
        }
        RoomAudioPlayback.Output output(RoomAudioPlayback.Frame f){
            return new RoomAudioPlayback.Output(){
                final AtomicBoolean closed=new AtomicBoolean();
                public void write(RoomAudioPlayback.Frame frame,int gain)throws Exception{
                    if(closed.get())throw new IOException("closed");
                    sample.set(frame.samples()[0]);volume.set(gain);writes.incrementAndGet();now.addAndGet(Math.round(frame.duration()));Thread.sleep(4);
                }
                public long queuedMs(){return 0;}
                public void pause(boolean paused){}
                public void flush(){}
                public void close(){closed.set(true);}
            };
        }
    }
    public static void controls()throws Exception{
        var f=new Fixture();var p=new RoomAudioPlayback(f::open,f::output,f.now::get);
        try{
            p.sync(target(FIRST,42000,true,1,37,f.now.get()));
            await(()->f.writes.get()>=4&&p.state()==RoomAudioPlayback.State.READY,"PCM starts at remote offset");
            check(f.start.get()==42000&&f.volume.get()==37&&f.sample.get()==1234,"late join audio and volume");
            int opens=f.opens.get();long pos=p.position();
            // Frequent snapshots and volume adjustments must not create new streams.
            for(int i=0;i<1000;i++)p.sync(target(FIRST,pos,true,1,20,f.now.get()));
            await(()->f.volume.get()==20,"volume in current stream");
            check(f.opens.get()==opens,"no per-tick opening");
            p.sync(target(FIRST,p.position(),false,2,20,f.now.get()));
            Thread.sleep(80);int paused=f.writes.get();Thread.sleep(80);
            check(f.writes.get()==paused,"no PCM while paused");
            check(f.opens.get()==opens&&f.closes.get()==0,"pause keeps the stream (no re-extract)");
            check(f.parked.get()==true,"pause parks the source decoder (stall watchdog stays off)");
            p.sync(target(FIRST,80000,true,3,14,f.now.get()));
            await(()->f.volume.get()==14&&f.start.get()>=80000&&f.writes.get()>paused,"forward seek + resume");
            p.sync(target(FIRST,1000,true,4,14,f.now.get()));
            await(()->f.start.get()<5000&&p.position()<8000,"backward seek");
            p.sync(target(FIRST,p.position(),true,5,0,f.now.get()));
            Thread.sleep(80);int muted=f.writes.get();Thread.sleep(80);
            check(f.writes.get()==muted,"mute emits no PCM");
            check(f.closes.get()==f.opens.get()-1,"mute keeps the stream");
            p.sync(target(SECOND,0,true,6,25,f.now.get()));
            await(()->f.sample.get()==5678&&f.volume.get()==25,"next track replaces PCM");
            p.stop();await(()->p.state()==RoomAudioPlayback.State.IDLE&&f.closes.get()==f.opens.get(),"leave closes network");
        }finally{p.shutdown();}
    }
    public static void failures()throws Exception{
        AtomicInteger calls=new AtomicInteger();AtomicLong now=new AtomicLong();
        var p=new RoomAudioPlayback((t,pos)->{calls.incrementAndGet();throw new IOException("reset");},f->{throw new AssertionError("unexpected mixer");},now::get);
        try{
            p.sync(target(FIRST,0,true,1,20,0));await(()->p.state()==RoomAudioPlayback.State.RETRYING,"first failure");
            now.set(3000);await(()->calls.get()==2&&p.state()==RoomAudioPlayback.State.RETRYING,"second retry");
            now.set(8000);await(()->p.state()==RoomAudioPlayback.State.UNAVAILABLE,"bounded retries");
            for(int i=0;i<1000;i++)p.sync(target(FIRST,i,true,1,20,now.get()));
            Thread.sleep(75);check(calls.get()==3,"no retry storm");
            p.retry();await(()->calls.get()==4,"manual retry");
        }finally{p.shutdown();}
        AtomicInteger denied=new AtomicInteger();
        var forbidden=new RoomAudioPlayback((t,pos)->{denied.incrementAndGet();throw new RoomAudioPlayback.Unavailable("denied");},f->{throw new AssertionError("unexpected audio");});
        try{forbidden.sync(target(FIRST,0,true,1,20,System.nanoTime()/1000000));
            await(()->forbidden.state()==RoomAudioPlayback.State.UNAVAILABLE,"terminal failure");check(denied.get()==1,"never retry restricted source");
        }finally{forbidden.shutdown();}
    }
    public static void cancellation()throws Exception{
        CountDownLatch entered=new CountDownLatch(1),released=new CountDownLatch(1);
        AtomicInteger closes=new AtomicInteger(),writes=new AtomicInteger();
        var p=new RoomAudioPlayback((t,pos)->{
            entered.countDown();released.await();
            return new RoomAudioPlayback.Opened(new RoomAudioPlayback.Decoder(){
                public RoomAudioPlayback.Frame next(){return new RoomAudioPlayback.Frame(new short[800],800,8000,1);}
                public void close(){closes.incrementAndGet();}
            },pos);
        },f->{writes.incrementAndGet();throw new AssertionError("stale access");});
        try{p.sync(target(FIRST,0,true,1,20,System.nanoTime()/1000000));check(entered.await(2,TimeUnit.SECONDS),"opening");
            p.stop();released.countDown();await(()->p.state()==RoomAudioPlayback.State.IDLE&&closes.get()==1,"close late stream");
            check(writes.get()==0,"late stream cannot open output");
        }finally{released.countDown();p.shutdown();}
        CountDownLatch reading=new CountDownLatch(1),closed=new CountDownLatch(1);
        var blocked=new RoomAudioPlayback((t,pos)->new RoomAudioPlayback.Opened(new RoomAudioPlayback.Decoder(){
            public RoomAudioPlayback.Frame next()throws Exception{reading.countDown();closed.await();throw new IOException("closed");}
            public void close(){closed.countDown();}
        },pos),f->{throw new AssertionError("stale output");});
        try{
            blocked.sync(target(FIRST,0,true,1,20,System.nanoTime()/1000000));check(reading.await(2,TimeUnit.SECONDS),"blocked decoder");
            blocked.stop();check(closed.await(2,TimeUnit.SECONDS),"canceller closes blocked decoder");await(()->blocked.state()==RoomAudioPlayback.State.IDLE,"blocked playback stopped");
        }finally{closed.countDown();blocked.shutdown();}
    }
    public static void pauseVsJump()throws Exception{
        var f=new Fixture();var p=new RoomAudioPlayback(f::open,f::output,f.now::get);
        try{
            p.sync(target(FIRST,30000,true,1,37,f.now.get()));
            await(()->p.state()==RoomAudioPlayback.State.READY&&f.writes.get()>=4,"playing at offset");
            int opens=f.opens.get();
            // A pause can arrive with a position up to a snapshot window behind the last estimate.
            p.sync(target(FIRST,p.position()-1500,false,2,37,f.now.get()));
            Thread.sleep(80);
            check(f.parked.get(),"pause parks the decoder");
            check(f.opens.get()==opens&&p.state()==RoomAudioPlayback.State.READY,"stale pause position keeps the stream");
            // A jump that big while still playing is a real seek and must restart.
            p.sync(target(FIRST,p.position()+9000,true,3,37,f.now.get()));
            await(()->f.opens.get()>opens,"forward seek while playing restarts");
        }finally{p.shutdown();}
    }
    public static void main(String[] args)throws Exception{controls();pauseVsJump();failures();cancellation();System.out.println("PASS: direct audio controls, bounded failure, no per-tick restart and cancellation");}
}
