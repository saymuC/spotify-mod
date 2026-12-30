package com.saymuc.spotifymod.ui.screens.party;

import java.util.*;
/** Presentation-only snapshot and commands. No transport, credentials or playback implementation. */
public final class PartyView {
    private PartyView(){}
    public enum Permission { ALLOW, APPROVAL_REQUIRED, DENY }
    public enum Action { CREATE, JOIN, LEAVE, CLOSE, SETTINGS, REMOVE, MOVE, CLEAR, APPROVE, REJECT,
        PAUSE, RESUME, NEXT, PREVIOUS, SEEK, KICK, TRANSFER, FRIEND, UNFRIEND, INVITE, BAN }
    public static final class Row {
        public final UUID id;
        public final String title, detail, image;
        public final boolean friend, server, locked, full, eligible, owner;
        public Row(UUID id,String title,String detail,boolean friend,boolean server,boolean locked,boolean full,boolean eligible,boolean owner){
            this(id,title,detail,friend,server,locked,full,eligible,owner,"");
        }
        public Row(UUID id,String title,String detail,boolean friend,boolean server,boolean locked,boolean full,boolean eligible,boolean owner,String image){
            this.image=image;this.id=id;this.title=title;this.detail=detail;this.friend=friend;this.server=server;this.locked=locked;this.full=full;this.eligible=eligible;this.owner=owner;
        }
        @Override public boolean equals(Object o){
            if(!(o instanceof Row))return false;Row r=(Row)o;
            return Objects.equals(id,r.id)&&Objects.equals(title,r.title)&&Objects.equals(detail,r.detail)&&Objects.equals(image,r.image)&&friend==r.friend&&server==r.server&&locked==r.locked&&full==r.full&&eligible==r.eligible&&owner==r.owner;
        }
        @Override public int hashCode(){return Objects.hash(id,title,detail,image,friend,server,locked,full,eligible,owner);}
    }
    public static final class State {
        public boolean available, ready, host, guest, guestConfigured, guestRetry, guestTrack, playing, locked;
        public UUID room, response;
        public String image="", name="", title="", artist="", audio="", connection="", error="", playerName="Jogador";
        public int capacity, occupancy;
        public long position, duration;
        public Permission permission=Permission.ALLOW;
        public List<Row> rooms=Collections.emptyList(), invites=Collections.emptyList(), people=Collections.emptyList(),
                members=Collections.emptyList(), queue=Collections.emptyList(), requests=Collections.emptyList();
    }
    public static final class Intent {
        public final Action action;
        public UUID target;
        public String name,pin;
        public int capacity;
        public Permission permission;
        public long value;
        public boolean flag;
        public Intent(Action action){this.action=Objects.requireNonNull(action);}
        public Intent target(UUID id){target=id;return this;}
        public Intent value(long v){value=v;return this;}
        public Intent flag(boolean f){flag=f;return this;}
        public Intent settings(String n,int c,Permission p,String code){name=n;capacity=c;permission=p;pin=code;return this;}
    }
    public interface Actions {
        UUID send(Intent intent);
        void refresh();
        boolean control(Action action,long value);
        boolean suggest(String text);
        void player();
        void close();
        void guestAudio();
    }
}
