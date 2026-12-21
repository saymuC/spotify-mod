package com.saymuc.spotifymod.party;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Host-scoped, world-owned moderation. Persist before acknowledging; never silently evict a ban. */
public final class RoomBans {
    private static final int MAX_BANS=100_000, MAX_PER_HOST=1024;
    private record Ban(UUID host,UUID player) {}
    private final Set<Ban> entries=new LinkedHashSet<>();
    private final Path path;
    private boolean readable=true;
    public RoomBans(){path=null;}
    public RoomBans(Path path){
        this.path=path;
        try{
            if(!Files.exists(path))return;
            if(Files.size(path)>MAX_BANS*74L)throw new IOException("Ban file oversized");
            for(String line:Files.readAllLines(path,StandardCharsets.UTF_8)){
                String[] ids=line.split(" ",-1);
                if(ids.length!=2||entries.size()>=MAX_BANS)throw new IOException("Invalid ban file");
                entries.add(new Ban(UUID.fromString(ids[0]),UUID.fromString(ids[1])));
            }
        }catch(IOException|IllegalArgumentException ex){readable=false;}
    }
    public boolean contains(UUID host,UUID player){return !readable||entries.contains(new Ban(host,player));}
    public boolean add(UUID host,UUID player){
        Ban b=new Ban(host,player);
        if(!readable)return false;
        if(entries.contains(b))return true;
        if(entries.size()>=MAX_BANS||entries.stream().filter(e->e.host.equals(host)).count()>=MAX_PER_HOST)return false;
        entries.add(b);
        if(path==null)return true;
        Path temp=null;
        try{
            Files.createDirectories(path.toAbsolutePath().getParent());
            temp=Files.createTempFile(path.toAbsolutePath().getParent(),"room-bans-",".tmp");
            Files.write(temp,entries.stream().map(e->e.host+" "+e.player).toList(),StandardCharsets.UTF_8);
            Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return true;
        }catch(IOException ex){entries.remove(b);return false;}
        finally{if(temp!=null)try{Files.deleteIfExists(temp);}catch(IOException ignored){}}
    }
}
