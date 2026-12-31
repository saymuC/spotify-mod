package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.saymuc.spotifymod.party.*;
import static com.saymuc.spotifymod.party.RoomProtocol.*;
import java.util.UUID;

/** Client-thread singleton; membership is independent of screens. Native playback remains local. */
final class PartyClient {
    private static final PartyClient INSTANCE=new PartyClient();
    private static final Gson GSON=new Gson();
    static PartyClient get(){return INSTANCE;}
    private final RoomRelayClient relay=new RoomRelayClient();
    private final RoomAudioEndpoint guestEndpoint=RoomAudioEndpoint.load(ClientPlatform.get().configDir().resolve("spotify-mod/room-audio.json"));
    private final RoomAuthorizedCatalog guestCatalog=RoomAuthorizedCatalog.load(ClientPlatform.get().configDir().resolve("spotify-mod"));
    private final RoomVideoSearch guestVideoSearch=new RoomVideoSearch();
    private final RoomAudioResolver guestResolver=new RoomAudioResolver(java.util.List.of(guestCatalog,guestEndpoint,guestVideoSearch));
    private final RoomAudioEngine guestEngine=new RoomAudioEngine(guestResolver,RoomLavaMp3::decode,RoomFfmpeg::decode);
    private final RoomAudioPlayback guestAudio=new RoomAudioPlayback(guestEngine::open,RoomMp3::output);
    private boolean guestMode;
    private int localVolume=20;
    private long localCheck,localSequence=-1;
    private Snapshot snapshot;
    private UUID relayEpoch;
    private long relayLastResponse;
    private boolean relayUnhealthy;
    private String relayMessage="";
    private long received,halfRtt,lastCheck,lastPing,lastSequence=-1,nextLoad,entered;
    private UUID lastRoom;
    private int attempts,persistent;
    private Boolean advertisedPremium;
    private UUID resolving;
    private long resolveDeadline;
    private Status reported;
    private String desired="";
    private boolean busy,wasDown;
    private long generation;
    private final PreviousPress previous=new PreviousPress();
    private PartyClient(){}
    void receiveNative(Snapshot next){if(!relay.configured())receive(next);}
    private static long now(){return System.nanoTime()/1_000_000;}
    boolean available(){return ClientPlatform.get().inWorld()&&(relay.configured()||ClientPlatform.get().nativeRooms());}
    boolean viaRelay(){return relay.configured();}
    String relayMessage(){return relayMessage;}
    void configureRelayFixture(String url,String key)throws java.io.IOException {
        if(active())throw new IllegalArgumentException("Saia da sala antes de trocar o transporte.");
        relay.fixture(url,key);reset();
    }
    private String playerName(){return ClientPlatform.get().playerName();}
    private void relayReceive(RelayWire.Response response){
        if(!relay.configured())return;
        if(relayEpoch!=null&&!relayEpoch.equals(response.epoch())){
            if(active()){ClientPlatform.get().spotify().partyStop();guestAudio.stop();}
            snapshot=null;desired="";generation++;reported=null;lastSequence=-1;resolving=null;
        }
        relayEpoch=response.epoch();relayLastResponse=now();relayUnhealthy=false;relayMessage="";
        receive(response.snapshot());
    }
    private void relayFailure(String message){if(relayMessage.isBlank()){com.saymuc.spotifymod.report.ReportDiagnostics.recordQuiet(com.saymuc.spotifymod.report.ReportPayload.Event.ROOM_CONNECTION,null);if(active())notice(message);}relayMessage=message;advertisedPremium=null;}

    Snapshot snapshot(){return snapshot;}
    Room room(){return snapshot==null?null:snapshot.room();}
    boolean active(){return room()!=null;}
    boolean canCreate(){var s=ClientPlatform.get().spotify();return s.hasPremium()&&!s.transportDown();}
    boolean host(){return active()&&room().host().equals(self());}
    UUID self(){return relay.configured()?relay.identity():ClientPlatform.get().playerId();}
    long position(){return PlaybackSync.position(room(),received,now(),halfRtt);}
    void open(Object parent){ClientPlatform.get().openRooms(parent);if(available())refresh();}
    void refresh(){advertise();long n=now();lastPing=n;send(Command.of(Action.LIST).value(n).flag(ClientPlatform.get().roomScreenOpen()));}
    private void advertise(){
        boolean premium=ClientPlatform.get().spotify().hasPremium();
        if(!Boolean.valueOf(premium).equals(advertisedPremium)&&send(Command.of(Action.CAPABILITY).flag(premium)))advertisedPremium=premium;
    }
    boolean localGuest(){return RoomSearchAccess.of(ClientPlatform.get().spotify().hasPremium(),active())==RoomSearchAccess.SUGGESTION;}
    int localVolume(){return localVolume;}
    void localVolume(int value){localVolume=VolumeSteps.clamp(value);localCheck=0;}
    boolean guestAudioConfigured(){return guestResolver.configured();}
    private String guestTrackUri(){
        Room r=room();
        return localGuest()&&r!=null&&r.current()!=null?r.current().track().uri():null;
    }
    boolean guestTrackAvailable(){return SpotifyUri.isCanonicalTrack(guestTrackUri());}
    java.net.URI guestTrackUrl(){return SpotifyUri.officialTrackUri(guestTrackUri());}
    boolean guestAudioUnavailable(){return localGuest()&&guestResolver.configured()&&guestAudio.state()==RoomAudioPlayback.State.UNAVAILABLE;}
    void retryGuestAudio(){if(guestAudioUnavailable())guestAudio.retry();}
    String localAudioLabel(){
        if(!localGuest()||room().current()==null)return "Sem música";
        if(!guestResolver.configured())return "Sem áudio integrado";
        if(localVolume==0)return "Silenciado";
        if(!room().playing())return "Em pausa";
        return switch(guestAudio.state()){
            case READY->"Áudio sincronizado";case BUFFERING,IDLE->"Carregando música";
            case RETRYING->"Reconectando áudio";case UNAVAILABLE->"Faixa indisponível";
        };
    }
    void shutdown(){guestAudio.shutdown();relay.reset();}
    PlaybackState guestState(PlaybackState local){
        Room r=room();
        if(r==null||ClientPlatform.get().spotify().hasPremium())return local;
        return RoomPlaybackView.guest(r,position(),localVolume,
            guestResolver.configured()&&r.playing()&&(guestAudio.state()==RoomAudioPlayback.State.BUFFERING||guestAudio.state()==RoomAudioPlayback.State.RETRYING));
    }
    boolean send(Command c){
        if(!available()){notice("Serviço de salas indisponível neste servidor.");return false;}
        if(c.action()==Action.CREATE&&ClientPlatform.get().spotify().hasPremium()){
            try{
                var spotify=ClientPlatform.get().spotify();var local=spotify.state();
                c=RoomCreateSeed.apply(c,local,spotify.framePositionMs()+(relay.configured()&&local.playing()?halfRtt:0));
            }
            catch(IllegalArgumentException e){notice(e.getMessage());return false;}
        }
        String json=GSON.toJson(c);
        if(json.length()>MAX_COMMAND){notice("Comando muito grande.");return false;}
        if(relay.configured())return relay.send(c,playerName(),ClientPlatform.get().spotify().hasPremium(),this::relayReceive,this::relayFailure);
        ClientPlatform.get().sendNativeRoom(json);return true;
    }
    void notice(String message){ClientPlatform.get().notice(message);}
    private void receive(Snapshot next){
        if(next==null||next.rooms()==null||next.online()==null||next.invites()==null||next.friends()==null||!available()||snapshot!=null&&!PlaybackSync.accepts(snapshot.revision(),next.revision()))return;
        Room old=room();long n=now();
        snapshot=next;received=n;
        if(next.echo()>0&&next.echo()<=n&&n-next.echo()<5000)halfRtt=Math.min(1000,(n-next.echo())/2);
        Room room=room();boolean switched=old==null?room!=null:room==null||!old.id().equals(room.id());
        if(switched){
            guestAudio.stop();guestMode=false;localCheck=0;localSequence=-1;
            generation++;resolving=null;desired="";attempts=0;busy=false;reported=null;lastSequence=-1;lastCheck=0;nextLoad=0;entered=n;
            if(RoomCreateSeed.preserve(old,room,self(),ClientPlatform.get().spotify().state())){
                // Do not introduce a seek/pause in the first tick of a seeded room.
                lastRoom=room.id();lastSequence=room.sequence();desired=room.current().track().uri();lastCheck=n;
            }else ClientPlatform.get().spotify().partyStop();
        }
        if(next.notice()!=null&&!next.notice().isBlank())notice(next.notice());
        if(next.error()!=null&&!next.error().isBlank())notice(next.error());
        ClientPlatform.get().refreshRooms();
    }
    void reset(){
        guestResolver.clear();
        guestAudio.stop();guestMode=false;localCheck=0;localSequence=-1;
        UUID prior=active()?room().id():null;
        relay.reset();
        if(prior!=null&&relay.configured())relay.leave(prior,playerName(),ClientPlatform.get().spotify().hasPremium());
        relayEpoch=null;relayLastResponse=0;relayUnhealthy=false;relayMessage="";
        snapshot=null;halfRtt=0;generation++;desired="";wasDown=false;lastRoom=null;lastSequence=-1;attempts=0;reported=null;busy=false;lastCheck=lastPing=nextLoad=0;advertisedPremium=null;resolving=null;
    }
    void tick(){
        if(!available()){guestAudio.stop();return;}
        long n=now();
        boolean browsing=ClientPlatform.get().roomScreenOpen();
        if(relay.configured()&&!active()&&!browsing)return;
        if(relay.configured()&&active()&&relayLastResponse>0&&n-relayLastResponse>15_000){
            if(!relayUnhealthy){relayUnhealthy=true;ClientPlatform.get().spotify().partyStop();guestAudio.stop();localCheck=0;desired="";lastSequence=-1;reported=null;}
            if(n-lastPing>=2000)refresh();
            return;
        }
        advertise();
        if(snapshot==null){if(n-lastPing>=2000)refresh();return;}
        if(n-lastPing>=(relay.configured()?(active()?1000:2000):15_000)&&(active()||browsing))refresh();
        Room r=room();if(r==null)return;
        SpotifyService s=ClientPlatform.get().spotify();
        if(resolving!=null&&(r.suggestions()==null||r.suggestions().stream().noneMatch(e->e.id().equals(resolving))))resolving=null;
        if(host()&&s.hasPremium()&&!s.transportDown())resolveSuggestions(r,n);
        if(!s.hasPremium()){
            if(!guestMode){guestMode=true;desired="";generation++;busy=false;lastSequence=-1;s.partyStop();}
            if(r.current()==null){guestAudio.stop();localSequence=-1;report(Status.GUEST);return;}
            if(guestResolver.configured()&&(r.sequence()!=localSequence||n-localCheck>=250)){
                localSequence=r.sequence();localCheck=n;
                Entry entry=r.current();
                guestAudio.sync(new RoomAudioPlayback.Target(entry.id(),entry.track(),position(),r.playing(),r.sequence(),n,localVolume));
            }
            Status status=!guestResolver.configured()?Status.UNAVAILABLE:!r.playing()?Status.GUEST:localVolume==0?Status.MUTED:switch(guestAudio.state()){
                case READY->Status.STREAMING;case BUFFERING,IDLE,RETRYING->Status.BUFFERING;case UNAVAILABLE->Status.UNAVAILABLE;
            };
            report(status);return;
        }
        if(guestMode){guestMode=false;guestAudio.stop();localSequence=-1;}
        boolean changed=!r.id().equals(lastRoom)||r.sequence()!=lastSequence;
        if(!changed&&n-lastCheck<(reported==Status.BUFFERING||reported==Status.SYNCHRONIZING?500:5000))return;
        lastCheck=n;lastRoom=r.id();lastSequence=r.sequence();
        if(r.current()==null){if(!desired.isEmpty()||s.state().playing())s.partyStop();desired="";report(Status.CONNECTED);return;}
        String uri=r.current().track().uri();
        if(!uri.equals(desired)){desired=uri;attempts=0;nextLoad=0;busy=false;generation++;persistent=0;}
        if(!s.isConnected()||s.transportDown()){wasDown=true;report(Status.UNAVAILABLE);return;}
        if(wasDown){wasDown=false;attempts=0;nextLoad=0;busy=false;}
        PlaybackState p=s.state();
        if(!uri.equals(p.uri())){
            report(Status.BUFFERING);
            if(!busy&&n>=nextLoad&&attempts<3){
                busy=true;attempts++;nextLoad=n+10_000;long token=generation;
                s.partyLoad(uri,ex->{if(token!=generation)return;busy=false;if(ex!=null)report(Status.UNAVAILABLE);});
            }else if(attempts>=3&&n>=nextLoad)report(Status.UNAVAILABLE);
            return;
        }
        if(p.buffering()){report(Status.BUFFERING);return;}
        if(!p.playing()&&r.playing()&&s.transportDown()){report(Status.UNAVAILABLE);return;}
        long target=position(),drift=Math.abs(target-p.positionMs());persistent=drift>500?persistent+1:0;
        boolean seek=PlaybackSync.seek(target,p.positionMs(),changed,persistent);
        if(seek||p.playing()!=r.playing()){
            report(Status.SYNCHRONIZING);
            s.partyAlign(uri,target,r.playing(),seek);
        }else report(Status.SYNCHRONIZED);
    }
    private void resolveSuggestions(Room r,long n){
        if(resolving!=null&&n<resolveDeadline)return;
        if(r.suggestions()==null||r.suggestions().isEmpty()){resolving=null;return;}
        Entry e=r.suggestions().get(0);resolving=e.id();resolveDeadline=n+12_000;
        UUID ticket=resolving,roomId=r.id();
        ClientPlatform.get().spotify().resolvePartyTrack(new SearchItem(e.track().uri(),"","",""),track->{
            if(!ticket.equals(resolving)||!host()||room()==null||!roomId.equals(room().id()))return;
            send(Command.of(Action.RESOLVE).target(ticket).track(track).flag(track!=null));
            // Keep the in-flight marker until the server removes the suggestion (or timeout).
        });
    }
    private void report(Status status){if(reported!=status&&send(Command.of(Action.STATUS).status(status)))reported=status;}
    boolean controls(Action action,long value){
        if(!active())return false;
        if(!host()){notice("Somente o Host controla a reprodução.");return true;}
        Command c=Command.of(action).value(value);
        if(action==Action.PREVIOUS)c=c.flag(previous.press(room().current()==null?"":room().current().track().uri(),System.nanoTime())==PreviousPress.Action.PREVIOUS);
        send(c);return true;
    }
    boolean add(SearchItem item){
        if(!active())return false;
        if(!item.uri().startsWith("spotify:track:")){notice("Escolha uma faixa individual.");return true;}
        if(!ClientPlatform.get().spotify().hasPremium()&&item.durationMs()<=0){suggest(item.uri());return true;}
        UUID roomId=room().id();
        ClientPlatform.get().spotify().resolvePartyTrack(item,track->{
            if(room()==null||!roomId.equals(room().id()))return;
            if(track==null){notice("Não foi possível obter a duração da faixa.");return;}
            send(Command.of(Action.ADD).track(track));
        });
        return true;
    }
    boolean suggest(String input){
        try{
            String uri=SpotifyUri.parse(input);
            if(!uri.matches("spotify:track:[0-9A-Za-z]{22}"))throw new IllegalArgumentException();
            return send(Command.of(Action.SUGGEST).track(new Track(uri,"","","",0)));
        }catch(IllegalArgumentException ex){notice("Cole um link ou URI de uma faixa do Spotify.");return false;}
    }
}

