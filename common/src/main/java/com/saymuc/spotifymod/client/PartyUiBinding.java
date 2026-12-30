package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol;
import static com.saymuc.spotifymod.party.RoomProtocol.*;
import com.saymuc.spotifymod.ui.screens.party.PartyView;
import java.util.*;
import java.util.function.Function;

/** UI-only boundary. Existing PartyClient is the sole sender and playback authority. */
final class PartyUiBinding implements PartyView.Actions {
    private final PartyClient party=PartyClient.get();
    private final Runnable player,close;
    private final java.util.function.Consumer<java.net.URI> external;
    private Snapshot cached;
    private PartyView.State state;
    PartyUiBinding(Runnable player,Runnable close,java.util.function.Consumer<java.net.URI> external){this.player=player;this.close=close;this.external=external;}
    PartyView.State state(){
        Snapshot s=party.snapshot();
        if(state==null||cached!=s){
            state=new PartyView.State();cached=s;
            if(s!=null){
                state.response=s.responseId();state.error=orEmpty(s.error());
                state.rooms=map(s.rooms(),d->new PartyView.Row(d.id(),d.name()+" · "+d.count()+"/"+d.capacity()+(d.protectedRoom()?" · PIN":""),d.hostName()+" · "+orEmpty(d.playing()),d.friend(),d.sameServer(),d.protectedRoom(),d.count()>=d.capacity(),true,false));
                state.invites=map(s.invites(),i->{
                    Directory d=s.rooms().stream().filter(r->r.id().equals(i.roomId())).findFirst().orElse(null);
                    return new PartyView.Row(i.roomId(),i.name(),"Convite de "+i.from(),false,true,d!=null&&d.protectedRoom(),d!=null&&d.count()>=d.capacity(),true,false);
                });
                state.people=map(s.online(),m->new PartyView.Row(m.id(),m.name(),s.friends().contains(m.id())?"Amigo":"Jogador",s.friends().contains(m.id()),true,false,false,true,Objects.equals(m.id(),party.self())));
                Room r=s.room();
                if(r!=null){
                    state.room=r.id();state.name=r.name();state.permission=PartyView.Permission.valueOf(r.permission().name());
                    state.locked=r.protectedRoom();state.occupancy=r.members().size();state.capacity=r.capacity();state.playing=r.playing();
                    if(r.current()!=null){Track t=r.current().track();state.title=orEmpty(t.title());state.artist=orEmpty(t.artist());state.image=orEmpty(t.uri());state.duration=t.durationMs();}
                    state.members=map(r.members(),m->new PartyView.Row(m.id(),m.name(),(r.host().equals(m.id())?"Anfitrião · ":"")+status(m.status()),false,true,false,false,m.premium()&&m.status()!=Status.RECONNECTING,Objects.equals(m.id(),party.self())));
                    state.queue=map(r.queue(),this::entry);state.requests=map(r.requests(),this::entry);
                }
            }
        }
        state.available=party.available();state.ready=party.canCreate();state.host=party.host();state.guest=party.localGuest();
        state.guestConfigured=party.guestAudioConfigured();state.guestRetry=party.guestAudioUnavailable();state.guestTrack=party.guestTrackAvailable();
        state.position=state.room==null?0:party.position();state.audio=state.guest?party.localAudioLabel():"";
        state.playerName=orEmpty(ClientPlatform.get().playerName());
        String connection=party.relayMessage();state.connection=!connection.isBlank()?connection:!state.available?"Serviço indisponível":s==null?"Carregando salas…":!state.ready&&state.room==null?"Premium necessário para criar uma sala.":"";
        return state;
    }
    private PartyView.Row entry(Entry e){Track t=e.track();return new PartyView.Row(e.id(),orEmpty(t.title()),orEmpty(t.artist())+" · "+e.addedByName(),false,true,false,false,true,Objects.equals(e.addedBy(),party.self()),orEmpty(t.uri()));}
    private static <T> List<PartyView.Row> map(List<T> input,Function<T,PartyView.Row> fn){List<PartyView.Row> out=new ArrayList<>();for(T item:input)out.add(fn.apply(item));return Collections.unmodifiableList(out);}
    private static String orEmpty(String value){return value==null?"":value;}
    private static String status(Status s){switch(s){case CONNECTED:return "Conectado";case BUFFERING:return "Carregando";case SYNCHRONIZING:return "Sincronizando";case SYNCHRONIZED:return "Sincronizado";case RECONNECTING:return "Reconectando";case UNAVAILABLE:return "Indisponível";case MUTED:return "Silenciado";case GUEST:return "Convidado";case STREAMING:return "Áudio sincronizado";default:return s.name();}}
    public UUID send(PartyView.Intent i){
        Command c=Command.of(RoomProtocol.Action.valueOf(i.action.name())).target(i.target).value(i.value).flag(i.flag)
                .settings(i.name,i.capacity,i.permission==null?null:Permission.valueOf(i.permission.name()),i.pin);
        return party.send(c)?c.requestId():null;
    }
    public boolean control(PartyView.Action action,long value){return party.controls(RoomProtocol.Action.valueOf(action.name()),value);}
    public void refresh(){if(party.available())party.refresh();}
    public boolean suggest(String text){return party.suggest(text);}
    public void player(){player.run();}
    public void close(){close.run();}
    public void guestAudio(){
        if(party.guestAudioConfigured()){party.retryGuestAudio();return;}
        java.net.URI uri=party.guestTrackUrl();if(uri!=null)try{external.accept(uri);}catch(RuntimeException ex){party.notice("Não foi possível abrir o Spotify.");}
    }
    List<String> imageKeys(){PartyView.State s=state();List<String> keys=new ArrayList<>();if(!s.image.isEmpty())keys.add(s.image);for(PartyView.Row r:s.queue)if(!r.image.isEmpty())keys.add(r.image);for(PartyView.Row r:s.requests)if(!r.image.isEmpty())keys.add(r.image);return keys;}
}
