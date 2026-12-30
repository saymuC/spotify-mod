package com.saymuc.spotifymod.party;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
import static com.saymuc.spotifymod.party.RoomProtocol.*;

/** Standalone metadata coordinator. No audio or account tokens. Public hosting requires
 * TLS termination by the hosting platform and uses random per-installation bearer identities. */
public final class RoomRelay implements AutoCloseable {
    // JDK HttpServer reads these process-wide settings at initialization. Production also
    // passes them at JVM startup, before any provider or server can be initialized.
    static {
        System.setProperty("sun.net.httpserver.maxReqTime","5");
        System.setProperty("sun.net.httpserver.timerMillis","1000");
    }
    private static final Gson GSON=new Gson();
    private static final int MAX_PEERS=256;
    private static final long PEER_TIMEOUT=15_000;
    private record Peer(long seen,boolean premium,long window,int requests){}
    private long admissionWindow;private int admissions;
    private final boolean publicMode;
    private final HttpServer server;
    private final ThreadPoolExecutor http;
    private final ScheduledExecutorService ticker=Executors.newSingleThreadScheduledExecutor();
    private final RoomManager rooms;
    private final Map<UUID,Peer> peers=new HashMap<>();
    private final Map<UUID,String> roomScopes=new HashMap<>();
    private final UUID epoch=UUID.randomUUID();
    private final byte[] accessKey;
    private final LongSupplier clock;
    public RoomRelay(InetSocketAddress address,String key,Path bans) throws IOException {
        this(address,key,bans,()->System.nanoTime()/1_000_000);
    }
    RoomRelay(InetSocketAddress address,String key,Path bans,LongSupplier clock) throws IOException {
        this(address,key,bans,clock,false);
    }
    RoomRelay(InetSocketAddress address,String key,Path bans,LongSupplier clock,boolean publicMode)throws IOException{
        this(address,key,bans,clock,publicMode,null);
    }
    RoomRelay(InetSocketAddress address,String key,Path bans,LongSupplier clock,boolean publicMode,ReportEndpoint.Sink reports)throws IOException{
        if(address.getAddress()==null||!publicMode&&!address.getAddress().isLoopbackAddress())throw new IllegalArgumentException("Bind to loopback; expose via HTTPS reverse proxy.");
        this.publicMode=publicMode;this.clock=clock;this.accessKey=key==null?new byte[0]:key.getBytes(StandardCharsets.UTF_8);
        rooms=new RoomManager(clock,new RoomBans(bans));
        server=HttpServer.create(address,64);
        http=new ThreadPoolExecutor(4,4,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(64),new ThreadPoolExecutor.AbortPolicy());
        server.setExecutor(http);server.createContext("/v1/room",this::handle);
        var reportEndpoint=new ReportEndpoint(reports,clock);
        server.createContext("/v1/report",reportEndpoint::handle);
        server.createContext("/healthz",x->{try(x){reply(x,"GET".equals(x.getRequestMethod())?200:405,"{}");}});
    }
    public void start(){server.start();ticker.scheduleAtFixedRate(this::expire,250,250,TimeUnit.MILLISECONDS);}
    public int port(){return server.getAddress().getPort();}
    private void handle(HttpExchange x){
        try(x){
            if(!x.getRequestURI().getPath().equals("/v1/room")||!"POST".equals(x.getRequestMethod())){reply(x,405,"");return;}
            String auth=x.getRequestHeaders().getFirst("Authorization"),key=x.getRequestHeaders().getFirst("X-Room-Key");
            if(auth==null||!auth.startsWith("Bearer ")||!MessageDigest.isEqual(accessKey,(key==null?"":key).getBytes(StandardCharsets.UTF_8))){reply(x,401,"");return;}
            UUID id;
            try{id=RelayWire.identity(auth.substring(7));}catch(IllegalArgumentException e){reply(x,401,"");return;}
            byte[] bytes=x.getRequestBody().readNBytes(RelayWire.MAX_REQUEST+1);
            if(bytes.length>RelayWire.MAX_REQUEST){reply(x,413,"");return;}
            RelayWire.Request request;
            try{request=GSON.fromJson(new String(bytes,StandardCharsets.UTF_8),RelayWire.Request.class);}
            catch(RuntimeException e){reply(x,400,"");return;}
            if(request==null||request.name()==null||request.command()==null||request.command().version()!=VERSION){reply(x,400,"");return;}
            String response=process(id,request);
            if(response==null){reply(x,429,"");return;}
            reply(x,200,response);
        }catch(IOException|RuntimeException ignored){/* No tokens, PINs, addresses or body in logs. */}
    }
    private synchronized String process(UUID id,RelayWire.Request req){
        long now=clock.getAsLong();expire();
        Peer p=peers.get(id);
        long window=now;int requests=1;
        if(p==null){
            if(peers.size()>=MAX_PEERS)return null;
            if(publicMode){
                if(now-admissionWindow>=1000){admissionWindow=now;admissions=0;}
                if(admissions>=16)return null;
                admissions++;
            }
            rooms.connect(id,req.name());
        }else if(publicMode&&now-p.window()<5000){
            if(p.requests()>=20)return null;
            window=p.window();requests=p.requests()+1;
        }
        if(p==null||p.premium()!=req.premium())rooms.execute(id,Command.of(Action.CAPABILITY).flag(req.premium()));
        peers.put(id,new Peer(now,req.premium(),window,requests));
        Command c=req.command();
        // The capability field and explicit command must agree; one identity cannot act for another.
        if(c.action()==Action.CAPABILITY)c=Command.of(Action.CAPABILITY).flag(req.premium());
        String error=rooms.execute(id,c);
        Snapshot snapshot=rooms.snapshot(id,error,c.action()==Action.LIST?c.value():0,req.command().requestId());
        if(c.action()==Action.CREATE&&error.isEmpty()&&snapshot.room()!=null)roomScopes.put(snapshot.room().id(),req.scope());
        var knownRooms=new HashSet<UUID>();
        for(var d:snapshot.rooms())knownRooms.add(d.id());
        roomScopes.keySet().retainAll(knownRooms);
        // A server list is scoped; friends and explicit invitations may cross worlds.
        if(!req.scope().isEmpty()){
            UUID ownRoom=snapshot.room()==null?null:snapshot.room().id();
            var invited=new HashSet<UUID>();for(var invite:snapshot.invites())invited.add(invite.roomId());
            var directory=snapshot.rooms().stream().map(d->d.scoped(req.scope().equals(roomScopes.get(d.id()))))
                .filter(d->d.sameServer()||d.friend()||invited.contains(d.id())||d.id().equals(ownRoom)).toList();
            snapshot=new Snapshot(snapshot.revision(),snapshot.room(),directory,snapshot.online(),snapshot.friends(),snapshot.invites(),snapshot.notice(),snapshot.echo(),snapshot.responseId(),snapshot.error());
        }
        rooms.takeDirty();
        String json=GSON.toJson(new RelayWire.Response(epoch,snapshot));
        return json.length()<=MAX_SNAPSHOT?json:null;
    }
    private synchronized void expire(){
        long now=clock.getAsLong();
        for(var it=peers.entrySet().iterator();it.hasNext();){
            var e=it.next();if(now-e.getValue().seen()>=PEER_TIMEOUT){rooms.disconnect(e.getKey());it.remove();}
        }
        rooms.tick();
    }
    private static void reply(HttpExchange x,int code,String text)throws IOException{
        byte[] data=text.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
        x.getResponseHeaders().set("Cache-Control","no-store");
        x.sendResponseHeaders(code,data.length);
        try(var stream=x.getResponseBody()){stream.write(data);}
    }
    @Override public void close(){server.stop(0);ticker.shutdownNow();http.shutdownNow();}
    public static void main(String[] args)throws Exception{
        String environmentPort=System.getenv("PORT");
        int port=args.length>0?Integer.parseInt(args[0]):environmentPort==null?8788:Integer.parseInt(environmentPort);
        boolean publiclyHosted="true".equalsIgnoreCase(System.getenv("SPOTIFY_ROOM_PUBLIC"));
        String key=publiclyHosted?"":System.getenv("SPOTIFY_ROOM_RELAY_KEY");
        if(!publiclyHosted&&(key==null||key.length()<16))throw new IllegalArgumentException("Set SPOTIFY_ROOM_RELAY_KEY (at least 16 characters).");
        RoomRelay service=new RoomRelay(new InetSocketAddress(publiclyHosted?"0.0.0.0":"127.0.0.1",port),key,
                Path.of("spotify-room-bans.txt"),()->System.nanoTime()/1_000_000,publiclyHosted,
                DiscordReportSink.fromEnvironment(System.getenv("SPOTIFY_ERROR_REPORT_WEBHOOK")));
        Runtime.getRuntime().addShutdownHook(new Thread(service::close));service.start();
        System.out.println("Music rooms coordinator listening on port "+service.port()+"; HTTPS termination required for public deployment.");
    }
}
