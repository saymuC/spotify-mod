package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.saymuc.spotifymod.party.RelayWire;
import com.saymuc.spotifymod.party.RoomProtocol;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Opt-in external room transport. Local secret never leaves the computer; each endpoint gets
 * a different derived identity. Requests are serialized, bounded and never run on a game tick. */
final class RoomRelayClient {
    private static final Gson GSON=new Gson();
    private record Config(String url,String key,String seed){}
    private final Path path=ClientPlatform.get().configDir().resolve("spotify-mod/room-relay.json");
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(8),r->{Thread t=new Thread(r,"spotify-room-relay");t.setDaemon(true);return t;});
    private long generation,backoffUntil;
    private final AtomicBoolean pollPending=new AtomicBoolean();
    private Config config=load();
    private Config load(){
        try{
            if(!Files.isRegularFile(path)){
                String url=System.getenv("SPOTIFY_MOD_ROOM_RELAY_URL"),key=System.getenv("SPOTIFY_MOD_ROOM_RELAY_KEY");
                if(url==null||url.isBlank()||key==null||key.isBlank())return null;
                configure(url,key);
                return config;
            }
            if(Files.size(path)>8192)return null;
            Config c=GSON.fromJson(Files.readString(path),Config.class);
            if(c==null||c.seed()==null||!c.seed().matches("[a-f0-9]{64}"))return null;
            if(c.url()!=null&&!c.url().isBlank())RelayWire.endpoint(c.url());
            return c;
        }catch(IOException|RuntimeException e){return null;}
    }
    boolean configured(){return config!=null&&config.url()!=null&&!config.url().isBlank();}
    String url(){return configured()?config.url():"";}
    UUID identity(){return configured()?RelayWire.identity(RelayWire.token(config.seed(),RelayWire.endpoint(config.url()))):null;}
    void configure(String url,String key)throws IOException{
        String normalized=url.strip();
        if(!normalized.isEmpty())RelayWire.endpoint(normalized);
        String seed=config==null?null:config.seed();
        if(seed==null){byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);seed=HexFormat.of().formatHex(bytes);}
        String actualKey=key.isEmpty()&&config!=null&&normalized.equals(config.url())?config.key():key;
        if(!normalized.isEmpty()&&(actualKey==null||actualKey.length()<16||actualKey.length()>256||actualKey.chars().anyMatch(c->Character.isISOControl(c)||c>127)))
            throw new IllegalArgumentException("Informe a chave de acesso do relay (16–256 caracteres ASCII).");
        Config next=new Config(normalized,normalized.isEmpty()?"":actualKey,seed);
        Files.createDirectories(path.getParent());Path temp=Files.createTempFile(path.getParent(),"room-relay-",".tmp");
        try{
            // Best effort owner-only permissions on POSIX. Never touch Spotify credentials.
            try{Files.setPosixFilePermissions(temp,java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));}
            catch(UnsupportedOperationException ignored){}
            Files.writeString(temp,GSON.toJson(next),StandardCharsets.UTF_8);
            try{Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
        reset();config=next;
    }
    void reset(){generation++;worker.getQueue().clear();pollPending.set(false);backoffUntil=0;}
    boolean send(RoomProtocol.Command command,String name,boolean premium,Consumer<RelayWire.Response> ok,Consumer<String> error){
        if(!configured()||System.nanoTime()<backoffUntil)return false;
        boolean poll=command.action()==RoomProtocol.Action.LIST;
        if(poll&&!pollPending.compareAndSet(false,true))return true;
        Config captured=config;long ticket=generation;
        try{worker.execute(()->{
            RelayWire.Response result=null;String failure=null;
            try{result=post(captured,new RelayWire.Request(name,command,premium));}
            catch(IOException|RuntimeException e){failure=e instanceof AccessDeniedException?"Chave de acesso do relay inválida.":"Relay indisponível; tentando reconectar.";}
            finally{if(poll)pollPending.set(false);}
            RelayWire.Response response=result;String message=failure;
            ClientPlatform.get().execute(()->{
                if(ticket!=generation)return;
                if(response!=null){backoffUntil=0;ok.accept(response);}
                else{backoffUntil=System.nanoTime()+2_000_000_000L;error.accept(message);}
            });
        });return true;}catch(RejectedExecutionException e){if(poll)pollPending.set(false);return false;}
    }
    void leave(UUID room,String name,boolean premium){
        if(!configured()||room==null)return;
        Config c=config;try{worker.execute(()->{
            try{post(c,new RelayWire.Request(name,RoomProtocol.Command.of(RoomProtocol.Action.LEAVE).target(room),premium));}
            catch(IOException|RuntimeException ignored){}
        });}catch(RejectedExecutionException ignored){}
    }
    private static RelayWire.Response post(Config c,RelayWire.Request request)throws IOException{
        URI endpoint=RelayWire.endpoint(c.url());
        HttpURLConnection connection=(HttpURLConnection)endpoint.toURL().openConnection();
        connection.setConnectTimeout(3000);connection.setReadTimeout(4000);connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod("POST");connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type","application/json");
        connection.setRequestProperty("Authorization","Bearer "+RelayWire.token(c.seed(),endpoint));
        connection.setRequestProperty("X-Room-Key",c.key());
        byte[] data=GSON.toJson(request).getBytes(StandardCharsets.UTF_8);
        if(data.length>RelayWire.MAX_REQUEST)throw new IOException("Room request too large");
        connection.setFixedLengthStreamingMode(data.length);
        try{
            try(var output=connection.getOutputStream()){output.write(data);}
            int code=connection.getResponseCode();
            if(code==401)throw new AccessDeniedException("Relay");
            if(code!=200)throw new IOException("Relay request failed");
            try(var input=connection.getInputStream()){
                byte[] bytes=input.readNBytes(RoomProtocol.MAX_SNAPSHOT*4+1);
                if(bytes.length>RoomProtocol.MAX_SNAPSHOT*4)throw new IOException("Relay response too large");
                RelayWire.Response response=GSON.fromJson(new String(bytes,StandardCharsets.UTF_8),RelayWire.Response.class);
                if(response==null||response.epoch()==null||response.snapshot()==null)throw new IOException("Invalid relay response");
                return response;
            }
        }finally{connection.disconnect();}
    }
}
