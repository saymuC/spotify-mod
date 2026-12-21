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

/** Standalone relay service. Bind locally behind an HTTPS reverse proxy; access key protects
 * private deployments. Never accepts or proxies Spotify tokens, files or audio. */
public final class RoomRelay implements AutoCloseable {
    private static final Gson GSON=new Gson();
    private static final int MAX_PEERS=256;
    private static final long PEER_TIMEOUT=15_000;
    private record Peer(long seen,boolean premium){}
    private final HttpServer server;
    private final ThreadPoolExecutor http;
    private final ScheduledExecutorService ticker=Executors.newSingleThreadScheduledExecutor();
    private final RoomManager rooms;
    private final Map<UUID,Peer> peers=new HashMap<>();
    private final UUID epoch=UUID.randomUUID();
    private final byte[] accessKey;
    private final LongSupplier clock;
    public RoomRelay(InetSocketAddress address,String key,Path bans) throws IOException {
        this(address,key,bans,()->System.nanoTime()/1_000_000);
    }
    RoomRelay(InetSocketAddress address,String key,Path bans,LongSupplier clock) throws IOException {
        if(address.getAddress()==null||!address.getAddress().isLoopbackAddress())throw new IllegalArgumentException("Bind to loopback; expose via HTTPS reverse proxy.");
        this.clock=clock;this.accessKey=key==null?new byte[0]:key.getBytes(StandardCharsets.UTF_8);
        rooms=new RoomManager(clock,new RoomBans(bans));
        server=HttpServer.create(address,64);
        http=new ThreadPoolExecutor(4,4,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(64),new ThreadPoolExecutor.AbortPolicy());
        server.setExecutor(http);server.createContext("/v1/room",this::handle);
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
        if(p==null){
            if(peers.size()>=MAX_PEERS)return null;
            rooms.connect(id,req.name());
        }
        if(p==null||p.premium()!=req.premium())rooms.execute(id,Command.of(Action.CAPABILITY).flag(req.premium()));
        peers.put(id,new Peer(now,req.premium()));
        Command c=req.command();
        // The capability field and explicit command must agree; one identity cannot act for another.
        if(c.action()==Action.CAPABILITY)c=Command.of(Action.CAPABILITY).flag(req.premium());
        String error=rooms.execute(id,c);
        Snapshot snapshot=rooms.snapshot(id,error,c.action()==Action.LIST?c.value():0,req.command().requestId());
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
        int port=args.length==0?8788:Integer.parseInt(args[0]);
        String key=System.getenv("SPOTIFY_ROOM_RELAY_KEY");
        if(key==null||key.length()<16)throw new IllegalArgumentException("Set SPOTIFY_ROOM_RELAY_KEY (at least 16 characters).");
        RoomRelay service=new RoomRelay(new InetSocketAddress("127.0.0.1",port),key,Path.of("spotify-room-bans.txt"));
        Runtime.getRuntime().addShutdownHook(new Thread(service::close));service.start();
        System.out.println("Music rooms relay listening on loopback port "+service.port()+"; use an HTTPS reverse proxy.");
    }
}
