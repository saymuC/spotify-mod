package com.saymuc.spotifymod.party;

import java.util.List;
import java.util.UUID;

/** Only metadata and commands are carried over the Minecraft connection, never audio or account tokens. */
public final class RoomProtocol {
    private RoomProtocol() {}
    public static final int VERSION = 4, MAX_COMMAND = 4096, MAX_SNAPSHOT = 196608;
    /** A room uses exactly one catalog for its lifetime; no cross-provider matching. */
    public enum Source { SPOTIFY, AUDIUS }
    public static boolean uriMatches(Source source,String uri){
        return uri!=null&&(source==Source.AUDIUS?uri.matches("audius:track:[0-9A-Za-z]{1,64}"):uri.matches("spotify:track:[0-9A-Za-z]{22}"));
    }
    public enum Permission { ALLOW, APPROVAL_REQUIRED, DENY }
    public enum Status { CONNECTED, BUFFERING, SYNCHRONIZING, SYNCHRONIZED, RECONNECTING, UNAVAILABLE, MUTED, GUEST, LOCAL }
    public enum Action { LIST, CREATE, JOIN, LEAVE, CLOSE, SETTINGS, ADD, REMOVE, MOVE, CLEAR, APPROVE, REJECT,
        PAUSE, RESUME, NEXT, PREVIOUS, SEEK, KICK, TRANSFER, STATUS, FRIEND, UNFRIEND, INVITE, CAPABILITY, BAN, SUGGEST, RESOLVE }
    public record Track(String uri, String title, String artist, String art, long durationMs) {}
    public record Entry(UUID id, UUID addedBy, String addedByName, Track track) {}
    public record Member(UUID id, String name, Status status, boolean premium) {}
    public record Directory(UUID id, String name, UUID host, String hostName, int count, int capacity,
                            boolean protectedRoom, String playing, boolean friend, Source source) {}
    public record Room(UUID id, String name, UUID host, int capacity, Permission permission, boolean protectedRoom,
                       long revision, long sequence, Entry current, boolean playing, long positionMs,
                       List<Member> members, List<Entry> queue, List<Entry> requests, List<Entry> suggestions, Source source) {}
    public record Invite(UUID roomId, String name, String from) {}
    public record Snapshot(long revision, Room room, List<Directory> rooms, List<Member> online,
                           List<UUID> friends, List<Invite> invites, String notice, long echo, UUID responseId, String error) {}
    /** Actor is deliberately absent: the transport supplies the authenticated player's UUID. */
    public record Command(int version, UUID requestId, Action action, UUID target, String name, int capacity,
                          Permission permission, String pin, Track track, long value, boolean flag, Status status, Source source) {
        public static Command of(Action action) {
            return new Command(VERSION, UUID.randomUUID(), action,null,null,0,null,null,null,0,false,null,action==Action.CREATE?Source.AUDIUS:Source.SPOTIFY);
        }
        public Command target(UUID id){return new Command(version,requestId,action,id,name,capacity,permission,pin,track,value,flag,status,source);}
        public Command settings(String name,int capacity,Permission permission,String pin){
            return new Command(version,requestId,action,target,name,capacity,permission,pin,track,value,flag,status,source);
        }
        public Command track(Track t){return new Command(version,requestId,action,target,name,capacity,permission,pin,t,value,flag,status,source);}
        public Command value(long v){return new Command(version,requestId,action,target,name,capacity,permission,pin,track,v,flag,status,source);}
        public Command flag(boolean f){return new Command(version,requestId,action,target,name,capacity,permission,pin,track,value,f,status,source);}
        public Command source(Source s){return new Command(version,requestId,action,target,name,capacity,permission,pin,track,value,flag,status,s);}
        public Command status(Status s){return new Command(version,requestId,action,target,name,capacity,permission,pin,track,value,flag,s,source);}
    }
}
