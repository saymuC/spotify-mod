package com.saymuc.spotifymod.party;

import com.google.gson.Gson;
import com.saymuc.spotifymod.SpotifyMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;
import java.util.concurrent.*;

/** Uses authenticated Minecraft connections as session identities. Each server owns its rooms.
 * Password hashing, JSON, and room mutations run on a bounded serial worker, never on the game tick.
 */
public final class RoomServer {
    private static final Gson GSON=new Gson();
    private static final Map<MinecraftServer,RoomServer> SERVERS=new IdentityHashMap<>();
    private final MinecraftServer server;
    private final RoomManager manager=new RoomManager(()->System.nanoTime()/1_000_000);
    private final Map<UUID,ServerPlayer> peers=new LinkedHashMap<>(); // server thread
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(512),r->{Thread t=new Thread(r,"spotify-rooms");t.setDaemon(true);return t;});
    private final Map<UUID,Integer> pending=new HashMap<>(); // one in-flight client command per tick
    private long lastTick;
    private volatile boolean closed;
    private RoomServer(MinecraftServer server){this.server=server;}
    public static void register(){
        RoomPackets.register();
        ServerLifecycleEvents.SERVER_STARTED.register(s->{if(!(s instanceof net.minecraft.server.dedicated.DedicatedServer)||s.usesAuthentication())SERVERS.put(s,new RoomServer(s));});
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{var service=SERVERS.remove(s);if(service!=null)service.stop();});
        ServerPlayConnectionEvents.JOIN.register((handler,sender,s)->{
            var r=SERVERS.get(s);if(r!=null&&ServerPlayNetworking.canSend(handler.player,RoomPackets.Update.TYPE))r.join(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,s)->{
            var r=SERVERS.get(s);if(r!=null)r.disconnect(handler.player);
        });
        ServerPlayNetworking.registerGlobalReceiver(RoomPackets.Request.TYPE,(packet,context)->{
            var r=SERVERS.get(context.server());if(r!=null)r.receive(context.player(),packet.json());
        });
        ServerTickEvents.END_SERVER_TICK.register(s->{var r=SERVERS.get(s);if(r!=null)r.tick();});
    }
    private void join(ServerPlayer p){
        UUID id=p.getUUID();if(peers.get(id)==p)return;
        peers.put(id,p);String name=p.getGameProfile().name();
        var targets=List.copyOf(peers.keySet());submit(()->{manager.connect(id,name);broadcast(targets,id,"",0);});
    }
    private void disconnect(ServerPlayer p){
        UUID id=p.getUUID();if(peers.get(id)!=p)return;
        peers.remove(id);pending.remove(id);var targets=List.copyOf(peers.keySet());
        submit(()->{manager.disconnect(id);broadcast(targets,null,"",0);});
    }
    private void receive(ServerPlayer p,String json){
        if(!ServerPlayNetworking.canSend(p,RoomPackets.Update.TYPE))return;
        if(peers.get(p.getUUID())!=p)join(p);
        UUID id=p.getUUID();
        if(pending.getOrDefault(id,0)>=4)return;pending.merge(id,1,Integer::sum); // bounded pressure before parsing/hashing
        var targets=List.copyOf(peers.keySet());
        if(!submit(()->{
            try{
                CommandEnvelope result=command(id,json);
                if(result.changed)broadcast(targets,id,result.error,result.echo);
                else send(id,manager.snapshot(id,result.error,result.echo));
            }finally{server.execute(()->release(id));}
        }))release(id);
    }
    private void release(UUID id){pending.computeIfPresent(id,(k,v)->v<=1?null:v-1);}
    private record CommandEnvelope(boolean changed,String error,long echo){}
    private CommandEnvelope command(UUID id,String json){
        long before=manager.revision();
        try{
            var c=GSON.fromJson(json,RoomProtocol.Command.class);
            String error=manager.execute(id,c);
            return new CommandEnvelope(before!=manager.revision(),error,c!=null&&c.action()==RoomProtocol.Action.LIST?c.value():0);
        }catch(RuntimeException ex){return new CommandEnvelope(false,"Comando inválido.",0);}
    }
    private void tick(){
        long now=System.nanoTime();if(now-lastTick<250_000_000L)return;lastTick=now;
        if(worker.getQueue().size()>64)return;
        var targets=List.copyOf(peers.keySet());
        submit(()->{long before=manager.revision();manager.tick();if(before!=manager.revision())broadcast(targets,null,"",0);});
    }
    private boolean submit(Runnable task){
        if(closed)return false;
        try{worker.execute(()->{try{task.run();}catch(RuntimeException ex){SpotifyMod.LOGGER.warn("Room service operation failed",ex);}});return true;}
        catch(RejectedExecutionException ignored){return false;}
    }
    private void broadcast(List<UUID> targets,UUID actor,String error,long echo){
        for(UUID id:targets)send(id,manager.snapshot(id,id.equals(actor)?error:"",id.equals(actor)?echo:0));
    }
    private void send(UUID id,RoomProtocol.Snapshot snapshot){
        String json=GSON.toJson(snapshot);
        if(json.length()>RoomProtocol.MAX_SNAPSHOT){SpotifyMod.LOGGER.warn("Room snapshot exceeded protocol bound");return;}
        server.execute(()->{if(closed)return;ServerPlayer p=peers.get(id);
            if(p!=null&&ServerPlayNetworking.canSend(p,RoomPackets.Update.TYPE))ServerPlayNetworking.send(p,new RoomPackets.Update(json));});
    }
    private void stop(){closed=true;worker.shutdownNow();peers.clear();pending.clear();}
}
