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

/** Automatically provisioned room coordination transport. Local secret never leaves the computer; each endpoint gets
 * a different derived identity. Requests are serialized, bounded and never run on a game tick. */
final class RoomRelayClient {
    private static final Gson GSON=new Gson();
    private record Config(String url,String key,String seed){}
    private final Path path=ClientPlatform.get().configDir().resolve("spotify-mod/room-identity.txt");
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(8),r->{Thread t=new Thread(r,"spotify-room-relay");t.setDaemon(true);return t;});
    private long generation,backoffUntil;
    private final AtomicBoolean pollPending=new AtomicBoolean();
    private Config config=load();
    private Config load(){
        String url=RoomDeployment.coordinatorUrl();
        if(url.isBlank())return null;
        try{return new Config(url,"",identitySeed());}
        catch(IOException|RuntimeException e){return null;}
    }
    private String identitySeed()throws IOException{
        if(Files.isRegularFile(path)&&Files.size(path)<=128){
            String seed=Files.readString(path).strip();
            if(seed.matches("[a-f0-9]{64}"))return seed;
        }
        byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
        String seed=HexFormat.of().formatHex(bytes);
        Files.createDirectories(path.getParent());Path temp=Files.createTempFile(path.getParent(),"room-identity-",".tmp");
        try{
            try{Files.setPosixFilePermissions(temp,java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));}
            catch(UnsupportedOperationException ignored){}
            Files.writeString(temp,seed,StandardCharsets.UTF_8);
            try{Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
        return seed;
    }
    boolean configured(){return config!=null&&!config.url().isBlank();}
    UUID identity(){return configured()?RelayWire.identity(RelayWire.token(config.seed(),RelayWire.endpoint(config.url()))):null;}
    // Only the graphical test harness can inject a loopback fixture. Never persisted as a URL/key.
    void fixture(String url,String key)throws IOException{
        if(url.isBlank()){reset();config=null;return;}
        URI u=RelayWire.endpoint(url);
        if(!"127.0.0.1".equals(u.getHost())&&!"localhost".equals(u.getHost()))throw new IllegalArgumentException("Loopback fixture only");
        reset();config=new Config(url,key,identitySeed());
    }
    void reset(){generation++;worker.getQueue().clear();pollPending.set(false);backoffUntil=0;}
    boolean send(RoomProtocol.Command command,String name,boolean premium,Consumer<RelayWire.Response> ok,Consumer<String> error){
        if(!configured()||System.nanoTime()<backoffUntil)return false;
        boolean poll=command.action()==RoomProtocol.Action.LIST;
        if(poll&&!pollPending.compareAndSet(false,true))return true;
        Config captured=config;long ticket=generation;String scope=ClientPlatform.get().roomScope();
        try{worker.execute(()->{
            RelayWire.Response result=null;String failure=null;
            try{result=post(captured,new RelayWire.Request(name,command,premium,scope));}
            catch(IOException|RuntimeException e){failure=e instanceof AccessDeniedException?"Coordenação recusou a conexão.":"Serviço de salas indisponível; tentando reconectar.";}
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
        Config c=config;String scope=ClientPlatform.get().roomScope();try{worker.execute(()->{
            try{post(c,new RelayWire.Request(name,RoomProtocol.Command.of(RoomProtocol.Action.LEAVE).target(room),premium,scope));}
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
        if(!c.key().isEmpty())connection.setRequestProperty("X-Room-Key",c.key());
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

