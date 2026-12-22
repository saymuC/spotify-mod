package com.saymuc.spotifymod.client;

import java.io.IOException;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

/** Deterministic transport/mixer fixtures: verify that actual PCM frames reach an output,
 * not just that state/metadata validates. No network or native sound device. */
public final class AudiusPlaybackChecks {
    private static final String FIRST="audius:track:A123",SECOND="audius:track:B456";
    private static void check(boolean b,String reason){if(!b)throw new AssertionError(reason);}
    private static void await(BooleanSupplier test,String name)throws Exception{
        long end=System.nanoTime()+4_000_000_000L;
        while(!test.getAsBoolean()&&System.nanoTime()<end)Thread.sleep(5);
        check(test.getAsBoolean(),name);
    }
    private static AudiusPlayback.Target target(String uri,long pos,boolean playing,long seq,int volume,long now){
        return new AudiusPlayback.Target(uri,180_000,pos,playing,seq,now,volume);
    }
    private static final class Fixture {
        final AtomicInteger opens=new AtomicInteger(),closes=new AtomicInteger(),writes=new AtomicInteger(),volume=new AtomicInteger(-1);
        final AtomicBoolean paused=new AtomicBoolean(),flushed=new AtomicBoolean();
        final AtomicLong now=new AtomicLong(1000);
        AudiusPlayback.Decoder decoder(String uri){
            opens.incrementAndGet();
            short[] data=new short[800];java.util.Arrays.fill(data,(short)(uri.equals(FIRST)?1234:5678));
            return new AudiusPlayback.Decoder(){
                int count;
                public AudiusPlayback.Frame next()throws Exception{count++;return count>1800?null:new AudiusPlayback.Frame(data,data.length,8000,1);}
                public void close(){closes.incrementAndGet();}
            };
        }
        AudiusPlayback.Output output(AudiusPlayback.Frame format){
            return new AudiusPlayback.Output(){
                public void write(AudiusPlayback.Frame f,int v)throws Exception{
                    check(f.samples()[0]==1234||f.samples()[0]==5678,"actual samples forwarded");
                    volume.set(v);writes.incrementAndGet();now.addAndGet(Math.round(f.duration()));Thread.sleep(3);
                }
                public long queuedMs(){return 0;}
                public void pause(boolean p){paused.set(p);}
                public void flush(){flushed.set(true);}
                public void close(){paused.set(true);}
            };
        }
    }
    static void controls()throws Exception{
        Fixture f=new Fixture();var p=new AudiusPlayback(f::decoder,f::output,f.now::get);
        try{
            p.sync(target(FIRST,5000,true,1,35,f.now.get()));
            await(()->f.writes.get()>=4,"late join PCM output");
            check(f.volume.get()==35&&p.position()>=4800&&p.state()==AudiusPlayback.State.READY,"late join and local volume");
            long pos=p.position();p.sync(target(FIRST,pos,false,2,35,f.now.get()));
            await(f.paused::get,"pause audio");int pausedAt=f.writes.get();Thread.sleep(80);
            check(pausedAt==f.writes.get(),"paused output quiet");
            p.sync(target(FIRST,pos,true,3,15,f.now.get()));
            await(()->f.volume.get()==15&&f.writes.get()>pausedAt,"resume and volume");
            p.sync(target(FIRST,20_000,true,4,15,f.now.get()));
            await(()->p.position()>=19_800&&f.flushed.get(),"forward seek");
            p.sync(target(FIRST,1000,true,5,15,f.now.get()));
            await(()->f.opens.get()>=2&&p.position()<6000,"backward seek reopens");
            p.sync(target(FIRST,p.position(),true,6,0,f.now.get()));
            await(f.paused::get,"mute");
            int before=f.writes.get();Thread.sleep(80);check(f.writes.get()==before,"muted no samples");
            p.sync(target(SECOND,0,true,7,25,f.now.get()));
            await(()->f.opens.get()>=3&&f.volume.get()==25&&f.writes.get()>before,"next track audio");
            p.stop();await(()->p.state()==AudiusPlayback.State.IDLE&&f.closes.get()==f.opens.get(),"leave releases stream");
        }finally{p.shutdown();}
    }
    static void failures()throws Exception{
        AtomicInteger opens=new AtomicInteger();AtomicLong time=new AtomicLong();
        var p=new AudiusPlayback(uri->{opens.incrementAndGet();throw new IOException("fixture reset");},f->{throw new AssertionError("unexpected sound");},time::get);
        try{
            p.sync(target(FIRST,0,true,1,20,0));await(()->p.state()==AudiusPlayback.State.RETRYING,"transient retry");
            time.set(6000);await(()->opens.get()==2&&p.state()==AudiusPlayback.State.RETRYING,"second attempt");
            time.set(17_000);await(()->p.state()==AudiusPlayback.State.UNAVAILABLE,"bounded failure");
            for(int i=0;i<100;i++)p.sync(target(FIRST,i,true,1,20,time.get()));
            Thread.sleep(100);check(opens.get()==3,"no retry storm during repeated ticks");
            p.retry();await(()->opens.get()==4&&p.state()==AudiusPlayback.State.RETRYING,"explicit retry starts a new bounded cycle");
        }finally{p.shutdown();}
        AtomicInteger denied=new AtomicInteger();var forbidden=new AudiusPlayback(uri->{denied.incrementAndGet();throw new AudiusPlayback.Unavailable("403");},f->{throw new AssertionError("gated audio");},time::get);
        try{
            forbidden.sync(target(FIRST,0,true,1,20,time.get()));await(()->forbidden.state()==AudiusPlayback.State.UNAVAILABLE,"gated unavailable");
            check(denied.get()==1,"no retries for denied access");
        }finally{forbidden.shutdown();}
    }
    static void latestWins()throws Exception{
        var entered=new java.util.concurrent.CountDownLatch(1);var release=new java.util.concurrent.CountDownLatch(1);
        var writes=new AtomicInteger();var closes=new AtomicInteger();
        var p=new AudiusPlayback(uri->{
            entered.countDown();release.await();
            return new AudiusPlayback.Decoder(){
                public AudiusPlayback.Frame next(){return new AudiusPlayback.Frame(new short[200],200,8000,1);}
                public void close(){closes.incrementAndGet();}
            };
        },f->{writes.incrementAndGet();throw new AssertionError("stale output");});
        try{
            long now=System.nanoTime()/1_000_000;p.sync(target(FIRST,0,true,1,20,now));
            check(entered.await(2,java.util.concurrent.TimeUnit.SECONDS),"open reached");
            p.stop();release.countDown();await(()->p.state()==AudiusPlayback.State.IDLE&&closes.get()==1,"stale stream closed");
            check(writes.get()==0,"late stream cannot play after leave");
        }finally{release.countDown();p.shutdown();}
    }
    public static void main(String[] args)throws Exception{
        controls();failures();latestWins();System.out.println("PASS: Audius streaming controls, bounded failures and stale stream cancellation");
    }
}
