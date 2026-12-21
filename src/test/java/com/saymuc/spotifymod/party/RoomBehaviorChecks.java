package com.saymuc.spotifymod.party;

import static com.saymuc.spotifymod.party.RoomProtocol.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Deterministic server and time fixtures, runnable with a JDK alone. */
public final class RoomBehaviorChecks {
    private static final UUID A=UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID B=UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID C=UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final Track TRACK=new Track("spotify:track:0000000000000000000001","Fixture","Artist","https://i.scdn.co/image/"+"a".repeat(40),180_000);
    private static final Track SECOND=new Track("spotify:track:0000000000000000000002","Second","Artist","",60_000);
    private static void check(boolean condition,String s){if(!condition)throw new AssertionError(s);}
    private static void ok(RoomManager m,UUID actor,Command c){String err=m.execute(actor,c);check(err.isEmpty(),c.action()+": "+err);}
    private static void denied(RoomManager m,UUID actor,Command c){check(!m.execute(actor,c).isEmpty(),"unexpected success "+c.action());}
    private static RoomManager manager(AtomicLong clock){var m=new RoomManager(clock::get);m.connect(A,"Host");m.connect(B,"Friend");m.connect(C,"Guest");for(UUID id:List.of(A,B,C))ok(m,id,Command.of(Action.CAPABILITY).flag(true));return m;}
    private static UUID create(RoomManager m,UUID host,int cap,Permission p,String pin){ok(m,host,Command.of(Action.CREATE).source(Source.SPOTIFY).settings("Fixture room",cap,p,pin));return room(m,host).id();}
    private static Room room(RoomManager m,UUID id){return m.snapshot(id,"",0).room();}
    private static Command join(UUID id,String pin){return Command.of(Action.JOIN).target(id).settings(null,0,null,pin);}
    public static void lifecycle(){
        var now=new AtomicLong(1000);var m=manager(now);UUID r=create(m,A,3,Permission.ALLOW,"0505");
        denied(m,B,join(r,"505"));ok(m,B,join(r,"0505"));ok(m,C,join(r,"0505"));
        check(room(m,A).members().size()==3,"join");
        denied(m,A,Command.of(Action.SETTINGS).settings("New",2,Permission.ALLOW,null));
        ok(m,A,Command.of(Action.SETTINGS).settings("New",3,Permission.APPROVAL_REQUIRED,"123456"));
        check(room(m,B).name().equals("New")&&room(m,C).protectedRoom(),"settings update");
        ok(m,A,Command.of(Action.TRANSFER).target(B));denied(m,A,Command.of(Action.CLOSE).flag(true));
        ok(m,B,Command.of(Action.KICK).target(C));check(room(m,C)==null,"kick");
        denied(m,C,Command.of(Action.ADD).track(TRACK));
        denied(m,C,join(r,"123456"));now.addAndGet(9_999);denied(m,C,join(r,"123456"));now.incrementAndGet();
        denied(m,C,join(r,"0505"));ok(m,C,join(r,"123456"));
        ok(m,B,Command.of(Action.LEAVE));check(room(m,A).host().equals(A),"oldest active host");
        denied(m,A,Command.of(Action.CLOSE));ok(m,A,Command.of(Action.CLOSE).flag(true));
        check(room(m,C)==null&&m.snapshot(A,"",0).rooms().isEmpty(),"closure");
    }
    public static void permissions(){
        var now=new AtomicLong();var m=manager(now);UUID r=create(m,A,3,Permission.APPROVAL_REQUIRED,"");
        ok(m,B,join(r,""));ok(m,C,join(r,""));
        var cmd=Command.of(Action.ADD).track(TRACK);ok(m,B,cmd);ok(m,B,cmd);
        Room a=room(m,A);check(a.queue().isEmpty()&&a.current()==null&&a.requests().size()==1,"approval/idempotency");
        check(room(m,C).requests().isEmpty(),"request privacy");
        UUID req=a.requests().getFirst().id();denied(m,B,Command.of(Action.APPROVE).target(req));
        ok(m,A,Command.of(Action.SETTINGS).settings("New",3,Permission.ALLOW,null));
        check(room(m,A).requests().size()==1,"pending kept");
        ok(m,A,Command.of(Action.APPROVE).target(req));denied(m,A,Command.of(Action.APPROVE).target(req));
        check(room(m,B).playing()&&room(m,B).current().track().equals(TRACK),"approved starts");
        ok(m,A,Command.of(Action.SETTINGS).settings("New",3,Permission.APPROVAL_REQUIRED,null));
        ok(m,B,Command.of(Action.ADD).track(SECOND));UUID req2=room(m,A).requests().getFirst().id();
        ok(m,A,Command.of(Action.REJECT).target(req2));check(room(m,B).requests().isEmpty(),"rejected");
        ok(m,B,Command.of(Action.ADD).track(TRACK));
        ok(m,A,Command.of(Action.SETTINGS).settings("New",3,Permission.DENY,null));
        check(room(m,B).requests().isEmpty(),"pending cancelled");
        denied(m,B,Command.of(Action.ADD).track(TRACK));
        ok(m,A,Command.of(Action.ADD).track(SECOND));
        denied(m,B,Command.of(Action.NEXT));denied(m,B,Command.of(Action.REMOVE).target(room(m,A).queue().getFirst().id()));
        ok(m,A,Command.of(Action.SETTINGS).settings("New",3,Permission.ALLOW,null));
        ok(m,C,Command.of(Action.ADD).track(TRACK));UUID last=room(m,A).queue().getLast().id();
        ok(m,A,Command.of(Action.MOVE).target(last).value(0));check(room(m,C).queue().getFirst().id().equals(last),"move");
        ok(m,C,Command.of(Action.REMOVE).target(last));check(room(m,A).queue().size()==1,"own removal");
    }
    public static void synchronization(){
        var now=new AtomicLong(1000);var m=manager(now);UUID r=create(m,A,3,Permission.ALLOW,"");
        ok(m,A,Command.of(Action.ADD).track(TRACK));ok(m,A,Command.of(Action.ADD).track(SECOND));now.addAndGet(90_000);
        ok(m,B,join(r,""));Room b=room(m,B);check(b.positionMs()==90_000,"late join");
        check(PlaybackSync.position(b,50_000,50_200,100)==90_300,"monotonic clock compensation");
        ok(m,A,Command.of(Action.PAUSE));now.addAndGet(10_000);check(room(m,B).positionMs()==90_000&&!room(m,B).playing(),"pause");
        ok(m,A,Command.of(Action.SEEK).value(170_000));ok(m,A,Command.of(Action.RESUME));now.addAndGet(10_000);m.tick();
        check(room(m,B).current().track().equals(SECOND)&&room(m,B).positionMs()==0,"automatic transition");
        ok(m,A,Command.of(Action.PREVIOUS).flag(true));check(room(m,B).current().track().equals(TRACK),"previous");
        ok(m,A,Command.of(Action.NEXT));now.addAndGet(60_000);m.tick();
        check(room(m,B).current()==null&&!room(m,B).playing(),"end idle");
        check(!PlaybackSync.seek(1000,900,false,5)&&!PlaybackSync.seek(2000,1300,false,1)&&PlaybackSync.seek(2000,1300,false,2)&&PlaybackSync.seek(2000,0,false,0),"drift thresholds");
        check(!PlaybackSync.accepts(42,41)&&PlaybackSync.accepts(42,42),"stale");
    }
    public static void reconnect(){
        var now=new AtomicLong();var m=manager(now);UUID r=create(m,A,3,Permission.ALLOW,"1234");
        ok(m,B,join(r,"1234"));ok(m,C,join(r,"1234"));ok(m,A,Command.of(Action.ADD).track(TRACK));
        m.disconnect(A);now.addAndGet(20_000);m.tick();check(room(m,B).host().equals(A)&&room(m,B).positionMs()==20_000,"host outage continuity");
        m.connect(A,"Host");check(room(m,A).id().equals(r),"resume without PIN");
        ok(m,A,Command.of(Action.CAPABILITY).flag(true));
        m.disconnect(A);now.addAndGet(30_000);m.tick();check(room(m,B).host().equals(B)&&room(m,B).positionMs()==50_000,"host transfer");
        m.connect(A,"Host");check(room(m,A)==null,"expired seat");
        ok(m,A,join(r,"1234"));check(room(m,A).host().equals(B),"original not re-promoted");
        m.disconnect(A);m.disconnect(B);m.disconnect(C);now.addAndGet(30_000);m.tick();m.connect(A,"Host");
        check(m.snapshot(A,"",0).rooms().isEmpty(),"empty room resources released");
    }
    public static void security(){
        var now=new AtomicLong();var m=manager(now);UUID r=create(m,A,2,Permission.ALLOW,"050505");
        denied(m,B,Command.of(Action.CREATE).source(Source.SPOTIFY).settings("Bad",8,Permission.ALLOW,"abc!"));
        for(int i=0;i<5;i++)denied(m,B,join(r,"0000"));denied(m,B,join(r,"050505"));
        now.addAndGet(60_001);ok(m,B,join(r,"050505"));
        denied(m,C,join(r,"050505"));denied(m,C,Command.of(Action.SEEK).value(1));
        denied(m,B,Command.of(Action.ADD).track(new Track("https://evil","X","X","",1000)));
        denied(m,B,Command.of(Action.ADD).track(new Track(TRACK.uri(),"X","X","",0)));
        denied(m,A,Command.of(Action.SETTINGS).settings("a\n",2,Permission.ALLOW,null));
        denied(m,UUID.randomUUID(),Command.of(Action.LIST));
        // Limit 100 pending, never silently drop a track or exceed bounds.
        for(int i=0;i<21;i++){for(int j=0;j<5;j++)ok(m,A,Command.of(Action.ADD).track(TRACK));now.addAndGet(10_000);if(i==19)break;}
        ok(m,A,Command.of(Action.ADD).track(TRACK));denied(m,A,Command.of(Action.ADD).track(TRACK));
        check(room(m,A).queue().size()==100,"queue bound");
    }
    public static void socialAndSwitch(){
        var now=new AtomicLong();var m=manager(now);UUID r=create(m,A,3,Permission.ALLOW,""),other=create(m,C,2,Permission.ALLOW,"0012");
        ok(m,B,Command.of(Action.FRIEND).target(A));check(m.snapshot(B,"",0).rooms().stream().filter(d->d.id().equals(r)).findFirst().orElseThrow().friend(),"friend filter");
        ok(m,A,Command.of(Action.INVITE).target(B));check(m.snapshot(B,"",0).invites().size()==1,"invite");
        ok(m,B,join(r,""));denied(m,B,join(other,"0012"));denied(m,B,join(other,"1111").flag(true));
        check(room(m,B).id().equals(r),"failed switch lost membership");ok(m,B,join(other,"0012").flag(true));check(room(m,B).id().equals(other),"switch");
    }
    public static void acknowledgmentsAndFanout(){
        var now=new AtomicLong();var m=manager(now);UUID r=create(m,A,2,Permission.ALLOW,"");
        m.takeDirty();ok(m,B,join(r,""));check(m.takeDirty().equals(Set.of(A,B)),"join fanout");
        ok(m,A,Command.of(Action.ADD).track(TRACK));check(m.takeDirty().equals(Set.of(A,B)),"track fanout");
        var id=UUID.randomUUID();var snap=m.snapshot(B,"Sem permissão",123,id);
        check(id.equals(snap.responseId())&&snap.error().equals("Sem permissão")&&snap.echo()==123,"ack correlation");
        check(!m.snapshot(C,"",0).rooms().isEmpty()&&room(m,C)==null,"external directory without membership");
        ok(m,A,Command.of(Action.INVITE).target(C));check(m.takeDirty().equals(Set.of(C)),"invite targeted");
        m.disconnect(B);now.set(31_000);m.connect(B,"Friend");check(room(m,B)==null,"expired seat restored without tick");
    }
    public static void concurrentLastSeat()throws Exception{
        var now=new AtomicLong();var m=manager(now);UUID r=create(m,A,2,Permission.ALLOW,"");
        try(var pool=Executors.newFixedThreadPool(2)){
            var gate=new CountDownLatch(1);
            var b=pool.submit(()->{gate.await();return m.execute(B,join(r,""));});
            var c=pool.submit(()->{gate.await();return m.execute(C,join(r,""));});gate.countDown();
            check(b.get().isEmpty()!=c.get().isEmpty(),"race admitted two or zero");
        }
        check(room(m,A).members().size()==2,"last seat size");
    }
    public static void load(){
        var now=new AtomicLong();var m=new RoomManager(now::get);long start=System.nanoTime();
        // 1000 authenticated sessions, 32-player room groups; simulated 24h churn, not a real soak.
        List<UUID> ids=new ArrayList<>();for(int i=0;i<1000;i++){UUID id=new UUID(0,i+1);ids.add(id);m.connect(id,"Player"+i);ok(m,id,Command.of(Action.CAPABILITY).flag(true));}
        for(int i=0;i<ids.size();i+=32){UUID host=ids.get(i),r=create(m,host,32,Permission.ALLOW,"");for(int j=i+1;j<Math.min(i+32,ids.size());j++)ok(m,ids.get(j),join(r,""));ok(m,host,Command.of(Action.ADD).track(TRACK));}
        for(int h=0;h<24;h++){now.addAndGet(3_600_000);m.tick();for(int i=0;i<ids.size();i+=32)ok(m,ids.get(i),Command.of(Action.ADD).track(TRACK));}
        for(UUID id:ids)m.disconnect(id);now.addAndGet(31_000);m.tick();m.connect(A,"Host");check(m.snapshot(A,"",0).rooms().isEmpty(),"load cleanup");
        long ms=(System.nanoTime()-start)/1_000_000;
        System.out.println("Room core 1000 sessions / 24 simulated hours: "+ms+" ms");
        check(ms<10_000,"room model performance regression");
    }
    public static void guestsAndModeration()throws Exception{
        var now=new AtomicLong();
        var path=java.nio.file.Files.createTempDirectory("room-bans-check").resolve("bans.txt");
        try{
            var m=new RoomManager(now::get,new RoomBans(path));
            m.connect(A,"Host");m.connect(B,"Guest");m.connect(C,"Eligible");
            denied(m,B,Command.of(Action.CREATE).source(Source.SPOTIFY).settings("Guest room",8,Permission.ALLOW,""));
            ok(m,A,Command.of(Action.CAPABILITY).flag(true));ok(m,C,Command.of(Action.CAPABILITY).flag(true));
            UUID r=create(m,A,4,Permission.APPROVAL_REQUIRED,"");
            ok(m,B,join(r,""));ok(m,C,join(r,""));
            check(room(m,B).members().stream().filter(p->p.id().equals(B)).findFirst().orElseThrow().status()==Status.GUEST,"guest status");
            denied(m,A,Command.of(Action.TRANSFER).target(B));
            denied(m,B,Command.of(Action.BAN).target(C));
            denied(m,B,Command.of(Action.ADD).track(TRACK));
            ok(m,B,Command.of(Action.SUGGEST).track(TRACK));
            check(room(m,B).suggestions().isEmpty()&&room(m,A).suggestions().size()==1&&room(m,A).current()==null,"suggestion host-only, no audio without resolution");
            var suggestion=room(m,A).suggestions().getFirst().id();
            denied(m,B,Command.of(Action.RESOLVE).target(suggestion).track(TRACK).flag(true));
            denied(m,A,Command.of(Action.RESOLVE).target(suggestion).track(SECOND).flag(true));
            ok(m,A,Command.of(Action.RESOLVE).target(suggestion).track(TRACK).flag(true));
            check(room(m,A).requests().size()==1&&room(m,A).current()==null,"approval after resolution");
            ok(m,A,Command.of(Action.APPROVE).target(suggestion));
            check(room(m,B).current().track().equals(TRACK),"guest sees metadata");
            ok(m,B,Command.of(Action.SUGGEST).track(SECOND));now.addAndGet(30_001);m.tick();
            check(room(m,A).suggestions().isEmpty(),"metadata timeout");
            ok(m,A,Command.of(Action.SETTINGS).settings("Fixture room",4,Permission.ALLOW,null));
            ok(m,B,Command.of(Action.SUGGEST).track(SECOND));var secondSuggestion=room(m,A).suggestions().getFirst().id();
            ok(m,A,Command.of(Action.RESOLVE).target(secondSuggestion).track(SECOND).flag(true));
            check(room(m,B).queue().size()==1,"guest suggestion allowed automatically");
            ok(m,B,Command.of(Action.SUGGEST).track(TRACK));var failedSuggestion=room(m,A).suggestions().getFirst().id();
            ok(m,A,Command.of(Action.RESOLVE).target(failedSuggestion).flag(false));
            check(room(m,A).suggestions().isEmpty(),"metadata failure removes suggestion");
            ok(m,A,Command.of(Action.SETTINGS).settings("Fixture room",4,Permission.DENY,null));
            denied(m,B,Command.of(Action.SUGGEST).track(TRACK));
            ok(m,A,Command.of(Action.KICK).target(B));denied(m,B,join(r,""));
            m.disconnect(B);m.connect(B,"Guest");denied(m,B,join(r,""));
            now.addAndGet(10_000);ok(m,B,join(r,""));
            ok(m,A,Command.of(Action.BAN).target(B));denied(m,B,join(r,""));
            m.disconnect(C);m.connect(C,"Eligible");denied(m,A,Command.of(Action.TRANSFER).target(C));
            ok(m,C,Command.of(Action.CAPABILITY).flag(true));ok(m,A,Command.of(Action.TRANSFER).target(C));ok(m,B,join(r,""));
            ok(m,C,Command.of(Action.LEAVE));check(room(m,A).host().equals(A)&&room(m,B)==null,"new host's bans enforced on transfer");
            ok(m,A,Command.of(Action.CLOSE).flag(true));now.addAndGet(61_000);
            UUID second=create(m,A,3,Permission.ALLOW,"");denied(m,B,join(second,""));
            var restarted=new RoomManager(now::get,new RoomBans(path));restarted.connect(A,"Host");restarted.connect(B,"Guest");
            ok(restarted,A,Command.of(Action.CAPABILITY).flag(true));UUID third=create(restarted,A,2,Permission.ALLOW,"");denied(restarted,B,join(third,""));
            ok(restarted,A,Command.of(Action.CAPABILITY).flag(false));now.addAndGet(30_001);restarted.tick();
            check(room(restarted,A)==null,"host losing premium closes without eligible successor");
        }finally{java.nio.file.Files.deleteIfExists(path);java.nio.file.Files.deleteIfExists(path.getParent());}
    }
    public static void creationSeedAndRelay(){
        var now=new AtomicLong(1000);var m=manager(now);
        var seed=Command.of(Action.CREATE).source(Source.SPOTIFY).settings("Seed room",8,Permission.ALLOW,"").track(TRACK).value(42_000).flag(true);
        ok(m,A,seed);Room r=room(m,A);
        check(r.current().track().equals(TRACK)&&r.positionMs()==42_000&&r.playing(),"atomic create with current song");
        now.addAndGet(500);check(room(m,A).positionMs()==42_500,"creation timeline advances");
        ok(m,A,Command.of(Action.PAUSE));ok(m,B,join(r.id(),""));check(!room(m,B).playing(),"guest sees paused room");
        ok(m,A,Command.of(Action.CLOSE).flag(true));
        ok(m,A,Command.of(Action.CREATE).source(Source.SPOTIFY).settings("Paused",8,Permission.ALLOW,"").track(TRACK).value(77_000).flag(false));
        now.addAndGet(1000);check(room(m,A).positionMs()==77_000&&!room(m,A).playing(),"paused import stays paused");
        var u=RelayWire.endpoint("https://room.example.com");var a=RelayWire.token("seed",u);
        check(a.equals(RelayWire.token("seed",RelayWire.endpoint("https://room.example.com/"))),"stable relay token");
        check(!a.equals(RelayWire.token("seed",RelayWire.endpoint("https://other.example.com"))),"separate endpoint identities");
        for(String invalid:List.of("http://example.com","https://user:pass@example.com","https://example.com/x","https://example.com?secret=x")){
            try{RelayWire.endpoint(invalid);throw new AssertionError("unsafe relay endpoint "+invalid);}catch(IllegalArgumentException expected){}
        }
        check(RelayWire.endpoint("http://127.0.0.1:8788").getPath().equals("/v1/room"),"loopback endpoint");
    }
    public static void audiusRooms(){
        var now=new AtomicLong(1000);var m=new RoomManager(now::get);
        m.connect(A,"Free host");m.connect(B,"Free guest");m.connect(C,"Other");
        Track audio=new Track("audius:track:AB12","Public track","Audius artist","",180_000);
        denied(m,A,Command.of(Action.CREATE).source(Source.SPOTIFY).settings("Spotify",8,Permission.ALLOW,""));
        denied(m,A,Command.of(Action.CREATE).source(Source.AUDIUS).settings("Audius",8,Permission.ALLOW,"").track(TRACK));
        ok(m,A,Command.of(Action.CREATE).settings("Automatic room",8,Permission.APPROVAL_REQUIRED,""));
        Room r=room(m,A);check(r.source()==Source.AUDIUS&&r.current()==null,"automatic free host room");
        check(m.snapshot(B,"",0).rooms().getFirst().source()==Source.AUDIUS,"directory catalog");
        ok(m,B,join(r.id(),""));ok(m,C,join(r.id(),""));
        denied(m,B,Command.of(Action.ADD).track(TRACK));
        denied(m,B,Command.of(Action.SUGGEST).track(TRACK));
        denied(m,A,Command.of(Action.ADD).track(new Track("audius:track:../bad","x","y","",1000)));
        ok(m,B,Command.of(Action.ADD).track(audio));
        check(room(m,A).requests().size()==1,"free guest approval");
        ok(m,A,Command.of(Action.APPROVE).target(room(m,A).requests().getFirst().id()));
        check(room(m,C).current().track().equals(audio)&&room(m,C).playing(),"free room playback timeline");
        now.addAndGet(40_000);m.tick();check(room(m,B).host().equals(A),"free host not evicted");
        ok(m,A,Command.of(Action.PAUSE));now.addAndGet(2000);check(room(m,C).positionMs()==40_000,"pause");
        ok(m,A,Command.of(Action.SEEK).value(80_000));ok(m,A,Command.of(Action.RESUME));
        ok(m,B,Command.of(Action.STATUS).status(Status.SYNCHRONIZED));
        check(room(m,A).members().stream().filter(v->v.id().equals(B)).findFirst().orElseThrow().status()==Status.SYNCHRONIZED,"guest audio status");
        ok(m,A,Command.of(Action.TRANSFER).target(B));check(room(m,A).host().equals(B),"free transfer");
        ok(m,B,Command.of(Action.SETTINGS).settings("Updated",8,Permission.ALLOW,null).source(Source.SPOTIFY));
        check(room(m,A).source()==Source.AUDIUS,"source immutable");
        ok(m,B,Command.of(Action.ADD).track(audio));now.addAndGet(100_000);m.tick();
        check(room(m,A).positionMs()==0&&room(m,A).current().track().equals(audio),"automatic next");
        m.disconnect(B);now.addAndGet(30_001);m.tick();check(room(m,A).host().equals(A),"free failover");
        ok(m,A,Command.of(Action.CLOSE).flag(true));check(room(m,C)==null,"cleanup");
        ok(m,A,Command.of(Action.CAPABILITY).flag(true));
        ok(m,A,Command.of(Action.CREATE).settings("Automatic Premium host",8,Permission.ALLOW,""));
        check(room(m,A).source()==Source.AUDIUS,"Premium host gets same automatic shared catalogue");
        ok(m,A,Command.of(Action.CLOSE).flag(true));
        now.addAndGet(60_001);
        ok(m,A,Command.of(Action.CREATE).source(null).settings("Missing source",8,Permission.ALLOW,""));
        check(room(m,A).source()==Source.AUDIUS,"missing source defaults to shared catalogue");
        ok(m,A,Command.of(Action.CLOSE).flag(true));
        create(m,A,8,Permission.ALLOW,"");denied(m,A,Command.of(Action.ADD).track(audio));
    }
    public static void main(String[] args)throws Exception{
        lifecycle();permissions();synchronization();reconnect();security();socialAndSwitch();acknowledgmentsAndFanout();concurrentLastSeat();load();guestsAndModeration();creationSeedAndRelay();audiusRooms();
        System.out.println("PASS: 12 music-room behavioral scenarios");
    }
}
