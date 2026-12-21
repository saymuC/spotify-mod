package com.saymuc.spotifymod.client;

import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

/** Latest-only public search; at most one request in flight and one replacement queued. */
final class AudiusCatalog {
    private record Request(long ticket,String query,Consumer<LookupResult<SearchItem>> callback){}
    private final Executor executor;
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"audius-catalog");t.setDaemon(true);return t;});
    private final AtomicReference<Request> pending=new AtomicReference<>();
    private final AtomicBoolean scheduled=new AtomicBoolean();
    private final AtomicLong ticket=new AtomicLong();
    AudiusCatalog(Executor executor){this.executor=executor;}
    void search(String query,Consumer<LookupResult<SearchItem>> callback){
        pending.set(new Request(ticket.incrementAndGet(),query,callback));schedule();
    }
    void cancel(){ticket.incrementAndGet();pending.set(null);}
    void shutdown(){cancel();worker.shutdownNow();}
    private void schedule(){
        if(!scheduled.compareAndSet(false,true))return;
        try{worker.execute(()->{
            try{
                Request r;
                while((r=pending.getAndSet(null))!=null){
                    LookupResult<SearchItem> result;
                    try{result=LookupResult.success(AudiusApi.search(r.query()));}
                    catch(Exception e){result=LookupResult.failure();}
                    Request done=r;LookupResult<SearchItem> outcome=result;
                    executor.execute(()->{if(ticket.get()==done.ticket())done.callback().accept(outcome);});
                }
            }finally{scheduled.set(false);if(pending.get()!=null)schedule();}
        });}catch(RejectedExecutionException ignored){scheduled.set(false);}
    }
}
