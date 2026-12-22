package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.saymuc.spotifymod.party.*;
import static com.saymuc.spotifymod.party.RoomProtocol.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.UUID;

/** Client-thread singleton; membership is independent of screens. Native playback remains local. */
final class PartyClient {
    private static final PartyClient INSTANCE=new PartyClient();
    private static final Gson GSON=new Gson();
    static PartyClient get(){return INSTANCE;}
    private final RoomRelayClient relay=new RoomRelayClient();
    private RoomAudioEndpoint guestEndpoint=RoomAudioEndpoint.load(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("spotify-mod/room-audio.json"));
    private RoomAudioPlayback guestAudio=RoomMp3.playback(guestEndpoint);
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
    static void register(){
        ClientPlayNetworking.registerGlobalReceiver(RoomPackets.Update.TYPE,(packet,context)->{
            try{
                Snapshot next=GSON.fromJson(packet.json(),Snapshot.class);
                context.client().execute(()->{if(!get().relay.configured())get().receive(next);});
            }catch(RuntimeException ignored){}
        });
        ClientPlayConnectionEvents.JOIN.register((handler,sender,client)->get().reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->get().reset());
        ScreenEvents.AFTER_INIT.register((client,screen,w,h)->{
            if(!(screen instanceof PauseScreen)||client.level==null)return;
            var buttons=Screens.getButtons(screen);
            int y=Math.max(4,h-23),x=Math.max(4,w/2-76);
            // Prefer a free bottom row; if other mods occupy it, use a free side.
            for(int candidate=y;candidate>=4;candidate-=22){
                final int cy=candidate, cx=x;
                if(buttons.stream().noneMatch(b->b.getX()<cx+152&&b.getX()+b.getWidth()>cx&&b.getY()<cy+20&&b.getY()+b.getHeight()>cy)){
                    y=candidate;break;
                }
            }
            buttons.add(Button.builder(Component.literal("♫ Salas de música"),b->get().open(screen)).bounds(x,y,152,20).build());
        });
    }
    private static long now(){return System.nanoTime()/1_000_000;}
    boolean available(){return Minecraft.getInstance().getConnection()!=null&&(relay.configured()||ClientPlayNetworking.canSend(RoomPackets.Request.TYPE));}
    boolean viaRelay(){return relay.configured();}
    String relayUrl(){return relay.url();}
    String relayMessage(){return relayMessage;}
    void configureRelay(String url,String key)throws java.io.IOException {
        if(active())throw new IllegalArgumentException("Saia da sala antes de trocar o transporte.");
        relay.configure(url,key);reset();
    }
    private String playerName(){return Minecraft.getInstance().player==null?"Jogador":Minecraft.getInstance().player.getName().getString();}
    private void relayReceive(RelayWire.Response response){
        if(!relay.configured())return;
        if(relayEpoch!=null&&!relayEpoch.equals(response.epoch())){
            if(active()){SpotifyModClient.spotify().partyStop();guestAudio.stop();}
            snapshot=null;desired="";generation++;reported=null;lastSequence=-1;resolving=null;
        }
        relayEpoch=response.epoch();relayLastResponse=now();relayUnhealthy=false;relayMessage="";
        receive(response.snapshot());
    }
    private void relayFailure(String message){if(relayMessage.isBlank()&&active())notice(message);relayMessage=message;advertisedPremium=null;}

    Snapshot snapshot(){return snapshot;}
    Room room(){return snapshot==null?null:snapshot.room();}
    boolean active(){return room()!=null;}
    boolean host(){return active()&&room().host().equals(self());}
    UUID self(){return relay.configured()?relay.identity():Minecraft.getInstance().player==null?null:Minecraft.getInstance().player.getUUID();}
    long position(){return PlaybackSync.position(room(),received,now(),halfRtt);}
    void open(Screen parent){Minecraft.getInstance().setScreen(new MusicRoomsScreen(parent));if(available())refresh();}
    void refresh(){advertise();long n=now();lastPing=n;send(Command.of(Action.LIST).value(n).flag(Minecraft.getInstance().screen instanceof MusicRoomsScreen));}
    private void advertise(){
        boolean premium=SpotifyModClient.spotify().hasPremium();
        if(!Boolean.valueOf(premium).equals(advertisedPremium)&&send(Command.of(Action.CAPABILITY).flag(premium)))advertisedPremium=premium;
    }
    boolean localGuest(){return RoomSearchAccess.of(SpotifyModClient.spotify().hasPremium(),active())==RoomSearchAccess.SUGGESTION;}
    int localVolume(){return localVolume;}
    void localVolume(int value){localVolume=VolumeSteps.clamp(value);localCheck=0;}
    boolean guestAudioUnavailable(){return localGuest()&&guestEndpoint.configured()&&guestAudio.state()==RoomAudioPlayback.State.UNAVAILABLE;}
    void retryGuestAudio(){if(guestAudioUnavailable())guestAudio.retry();}
    String localAudioLabel(){
        if(!localGuest()||room().current()==null)return "Sem música";
        if(!guestEndpoint.configured())return "Áudio indisponível";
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
        if(r==null||SpotifyModClient.spotify().hasPremium())return local;
        return RoomPlaybackView.guest(r,position(),localVolume,
            guestEndpoint.configured()&&r.playing()&&(guestAudio.state()==RoomAudioPlayback.State.BUFFERING||guestAudio.state()==RoomAudioPlayback.State.RETRYING));
    }
    boolean send(Command c){
        if(!available()){notice("Configure um relay para jogar em servidores sem o mod.");return false;}
        if(c.action()==Action.CREATE&&SpotifyModClient.spotify().hasPremium()){
            try{
                var spotify=SpotifyModClient.spotify();var local=spotify.state();
                c=RoomCreateSeed.apply(c,local,spotify.framePositionMs()+(relay.configured()&&local.playing()?halfRtt:0));
            }
            catch(IllegalArgumentException e){notice(e.getMessage());return false;}
        }
        String json=GSON.toJson(c);
        if(json.length()>MAX_COMMAND){notice("Comando muito grande.");return false;}
        if(relay.configured())return relay.send(c,playerName(),SpotifyModClient.spotify().hasPremium(),this::relayReceive,this::relayFailure);
        ClientPlayNetworking.send(new RoomPackets.Request(json));return true;
    }
    void notice(String message){SpotifyModClient.showToast(Component.literal(message));}
    private void receive(Snapshot next){
        if(next==null||next.rooms()==null||next.online()==null||next.invites()==null||next.friends()==null||!available()||snapshot!=null&&!PlaybackSync.accepts(snapshot.revision(),next.revision()))return;
        Room old=room();long n=now();
        snapshot=next;received=n;
        if(next.echo()>0&&next.echo()<=n&&n-next.echo()<5000)halfRtt=Math.min(1000,(n-next.echo())/2);
        Room room=room();boolean switched=old==null?room!=null:room==null||!old.id().equals(room.id());
        if(switched){
            guestAudio.stop();guestMode=false;localCheck=0;localSequence=-1;
            generation++;resolving=null;desired="";attempts=0;busy=false;reported=null;lastSequence=-1;lastCheck=0;nextLoad=0;entered=n;
            if(RoomCreateSeed.preserve(old,room,self(),SpotifyModClient.spotify().state())){
                // Do not introduce a seek/pause in the first tick of a seeded room.
                lastRoom=room.id();lastSequence=room.sequence();desired=room.current().track().uri();lastCheck=n;
            }else SpotifyModClient.spotify().partyStop();
        }
        if(next.notice()!=null&&!next.notice().isBlank())notice(next.notice());
        if(next.error()!=null&&!next.error().isBlank())notice(next.error());
        if(Minecraft.getInstance().screen instanceof MusicRoomsScreen screen)screen.changed();
    }
    void reset(){
        guestAudio.stop();guestMode=false;localCheck=0;localSequence=-1;
        UUID prior=active()?room().id():null;
        relay.reset();
        if(prior!=null&&relay.configured())relay.leave(prior,playerName(),SpotifyModClient.spotify().hasPremium());
        relayEpoch=null;relayLastResponse=0;relayUnhealthy=false;relayMessage="";
        snapshot=null;halfRtt=0;generation++;desired="";wasDown=false;lastRoom=null;lastSequence=-1;attempts=0;reported=null;busy=false;lastCheck=lastPing=nextLoad=0;advertisedPremium=null;resolving=null;
    }
    void tick(){
        if(!available()){guestAudio.stop();return;}
        long n=now();
        boolean browsing=Minecraft.getInstance().screen instanceof MusicRoomsScreen;
        if(relay.configured()&&!active()&&!browsing)return;
        if(relay.configured()&&active()&&relayLastResponse>0&&n-relayLastResponse>15_000){
            if(!relayUnhealthy){relayUnhealthy=true;SpotifyModClient.spotify().partyStop();guestAudio.stop();localCheck=0;desired="";lastSequence=-1;reported=null;}
            if(n-lastPing>=2000)refresh();
            return;
        }
        advertise();
        if(snapshot==null){if(n-lastPing>=2000)refresh();return;}
        if(n-lastPing>=(relay.configured()?(active()?1000:2000):15_000)&&(active()||browsing))refresh();
        Room r=room();if(r==null)return;
        SpotifyService s=SpotifyModClient.spotify();
        if(resolving!=null&&(r.suggestions()==null||r.suggestions().stream().noneMatch(e->e.id().equals(resolving))))resolving=null;
        if(host()&&s.hasPremium()&&!s.transportDown())resolveSuggestions(r,n);
        if(!s.hasPremium()){
            if(!guestMode){guestMode=true;desired="";generation++;busy=false;lastSequence=-1;s.partyStop();}
            if(r.current()==null){guestAudio.stop();localSequence=-1;report(Status.GUEST);return;}
            if(guestEndpoint.configured()&&(r.sequence()!=localSequence||n-localCheck>=250)){
                localSequence=r.sequence();localCheck=n;
                Entry entry=r.current();
                guestAudio.sync(new RoomAudioPlayback.Target(entry.id(),entry.track(),position(),r.playing(),r.sequence(),n,localVolume));
            }
            Status status=!guestEndpoint.configured()?Status.UNAVAILABLE:!r.playing()?Status.GUEST:localVolume==0?Status.MUTED:switch(guestAudio.state()){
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
        Entry e=r.suggestions().getFirst();resolving=e.id();resolveDeadline=n+12_000;
        UUID ticket=resolving,roomId=r.id();
        SpotifyModClient.spotify().resolvePartyTrack(new SearchItem(e.track().uri(),"","",""),track->{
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
        if(!SpotifyModClient.spotify().hasPremium()&&item.durationMs()<=0){suggest(item.uri());return true;}
        UUID roomId=room().id();
        SpotifyModClient.spotify().resolvePartyTrack(item,track->{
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
