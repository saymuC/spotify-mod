package com.saymuc.spotifymod.client;

import static com.saymuc.spotifymod.party.RoomProtocol.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** One screen for discovery, configuration and the active room. Closing never changes membership. */
final class MusicRoomsScreen extends Screen {
    private enum Page { BROWSE, ROOM, CREATE, SETTINGS, JOIN, LEAVE, CLOSE, PEOPLE, MEMBER, BAN, SUGGEST }
    private enum Tab { QUEUE, REQUESTS, MEMBERS, FRIENDS }
    private final Screen parent;
    private final PartyClient party=PartyClient.get();
    private Page page;
    private Tab tab=Tab.QUEUE;
    private boolean friendsOnly,lastAvailable;
    private int offset,memberOffset,x,y,w,h,listTop,listBottom,queueX;
    private String filter="",error="";
    private UUID target,knownRoom;
    private Directory joinRoom;
    private Member selectedMember;
    private long revision=-1;
    private EditBox name,capacity,pin,search,link;
    private Permission permission=Permission.ALLOW;
    private boolean protectedRoom,changePin;
    private UUID pending;
    private long pendingSince;
    private final List<Directory> visibleRooms=new ArrayList<>();
    private final List<Entry> visibleEntries=new ArrayList<>();
    private final List<Member> visibleMembers=new ArrayList<>();
    private final List<Member> visiblePeople=new ArrayList<>();
    MusicRoomsScreen(Screen parent){super(Component.literal("Salas de música"));this.parent=parent;page=party.active()?Page.ROOM:Page.BROWSE;knownRoom=party.active()?party.room().id():null;}
    private String tr(String s,int max){return font.plainSubstrByWidth(s==null?"":s,Math.max(0,max));}
    private Button button(String label,int bx,int by,int bw,int bh,Runnable run){
        return addRenderableWidget(Button.builder(Component.literal(label),b->run.run()).bounds(bx,by,Math.max(1,bw),bh).build());
    }
    private void page(Page next){page=next;offset=memberOffset=0;error="";pending=null;rebuildWidgets();}
    private void back(){page(party.active()?Page.ROOM:Page.BROWSE);}
    @Override public void onClose(){minecraft.setScreen(parent);if(party.available())party.refresh();}
    @Override public boolean isPauseScreen(){return false;}
    void changed(){
        if(minecraft==null||minecraft.screen!=this)return;
        var snap=party.snapshot();if(snap==null)return;
        UUID room=party.active()?party.room().id():null;
        boolean switched=!Objects.equals(room,knownRoom);
        if(switched){knownRoom=room;page(room==null?Page.BROWSE:Page.ROOM);return;}
        if(pending!=null&&pending.equals(snap.responseId())){pending=null;error=snap.error();if(error.isBlank()&&page==Page.SETTINGS){back();return;}}
        if(revision==snap.revision())return;
        revision=snap.revision();
        if(page==Page.BROWSE)refreshRows();else if(page==Page.ROOM||page==Page.PEOPLE||page==Page.MEMBER)rebuildWidgets();

    }
    @Override protected void init(){
        w=Math.min(650,Math.max(1,width-12));h=Math.min(390,Math.max(1,height-12));x=(width-w)/2;y=(height-h)/2;
        listTop=y+63;listBottom=y+h-29;queueX=x+8;
        lastAvailable=party.available();createButton=null;guestAction=null;
        visibleRooms.clear();visibleEntries.clear();visibleMembers.clear();visiblePeople.clear();
        button("×",x+w-25,y+5,20,18,this::onClose);
        if(!party.available()){
            createButton=button("+ Criar sala",x+w-95,y+h-25,88,19,()->{});createButton.active=false;
            createButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Este servidor não oferece o protocolo de salas.")));
            button("Voltar",x+8,y+h-24,72,18,this::onClose);return;
        }
        switch(page){
            case BROWSE -> browser();
            case ROOM -> room();
            case CREATE,SETTINGS -> form();
            case JOIN -> join();
            case LEAVE,CLOSE -> confirmation();
            case PEOPLE -> people();
            case MEMBER -> member();
            case BAN -> ban();
            case SUGGEST -> suggestion();
        }
    }
    private void browser(){
        button(party.viaRelay()?"Global":"Servidor",x+7,y+26,69,18,()->{friendsOnly=false;offset=0;rebuildWidgets();}).active=friendsOnly;
        button("Amigos",x+79,y+26,62,18,()->{friendsOnly=true;offset=0;rebuildWidgets();}).active=!friendsOnly;
        button("Jogadores",x+w-82,y+26,75,18,()->page(Page.PEOPLE));
        int sw=Math.max(48,w-20);
        search=new EditBox(font,x+7,y+47,sw,16,Component.literal("Pesquisar salas"));
        search.setHint(Component.literal("Nome da sala ou Host"));search.setValue(filter);search.setMaxLength(80);
        search.setResponder(v->{filter=v;offset=0;refreshRows();});addRenderableWidget(search);
        listTop=y+67;listBottom=y+h-30;
        createButton=button(party.active()?"Minha sala":"+ Criar sala",x+w-95,y+h-25,88,19,()->{if(party.active()){page(Page.ROOM);return;}if(!ready())return;permission=Permission.ALLOW;protectedRoom=false;changePin=false;page(Page.CREATE);});
        createButton.active=party.active()||party.canCreate();
        if(!party.active())createButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("É necessário Spotify Premium conectado para criar uma sala.")));
        button("Atualizar",x+7,y+h-25,62,19,party::refresh);
        fillDirectory();
    }
    private boolean ready(){if(party.canCreate())return true;party.notice("Para criar uma sala, conecte uma conta Spotify Premium.");return false;}
    private void refreshRows(){
        // Preserve typed text and focus. Rebuild only visible rows on the next tick.
        refreshPending=true;
    }
    private boolean refreshPending;
    @Override public void tick(){
        if(lastAvailable!=party.available()){rebuildWidgets();if(party.available())party.refresh();}
        if(createButton!=null)createButton.active=party.available()&&(party.active()||party.canCreate());
        if(guestAction!=null)guestAction.active=party.guestAudioConfigured()?party.guestAudioUnavailable():party.guestTrackAvailable();
        if(pending!=null&&System.nanoTime()-pendingSince>8_000_000_000L){pending=null;error="Sem resposta. Tente novamente.";}
        if(refreshPending){refreshPending=false;boolean focused=search!=null&&search.isFocused();rebuildWidgets();if(focused&&page==Page.BROWSE&&search!=null)setInitialFocus(search);}
    }
    private void fillDirectory(){
        var snap=party.snapshot();if(snap==null)return;
        String f=filter.toLowerCase(Locale.ROOT);
        var all=snap.rooms().stream().filter(r->!friendsOnly||r.friend()).filter(r->r.name().toLowerCase(Locale.ROOT).contains(f)||r.hostName().toLowerCase(Locale.ROOT).contains(f)).toList();
        int rows=Math.max(1,(listBottom-listTop)/34);offset=Math.max(0,Math.min(offset,Math.max(0,all.size()-rows)));
        for(int i=offset;i<Math.min(all.size(),offset+rows);i++){
            var r=all.get(i);visibleRooms.add(r);int ry=listTop+(i-offset)*34;
            button(r.count()>=r.capacity()?"Lotada":"Entrar",x+w-64,ry+8,56,18,()->joinPrompt(r)).active=r.count()<r.capacity();
        }
        // Invitations are visible in the directory footer via a separate list of users.
        if(!snap.invites().isEmpty())button("Convite ("+snap.invites().size()+")",x+72,y+h-25,77,19,()->{
            var invite=snap.invites().getFirst();snap.rooms().stream().filter(r->r.id().equals(invite.roomId())).findFirst().ifPresent(this::joinPrompt);
        });
    }
    private void submit(Command c){
        if(pending!=null)return;
        pending=c.requestId();pendingSince=System.nanoTime();error="";
        if(!party.send(c))pending=null;
    }
    private void joinPrompt(Directory r){
        joinRoom=r;target=r.id();
        if(r.protectedRoom()||party.active()){page(Page.JOIN);return;}
        submit(Command.of(Action.JOIN).target(r.id()).settings(null,0,null,""));
    }
    private void join(){
        if(joinRoom==null){back();return;}
        if(joinRoom.protectedRoom()){
            pin=new EditBox(font,x+10,y+65,Math.min(w-20,145),20,Component.literal("Senha numérica"));
            pin.setMaxLength(6);pin.setFilter(s->s.matches("[0-9]{0,6}"));addRenderableWidget(pin);
        }else pin=null;
        button("Cancelar",x+8,y+h-25,70,19,this::back);
        button(party.active()?"Trocar de sala":"Entrar",x+w-105,y+h-25,97,19,()->{
            submit(Command.of(Action.JOIN).target(target).settings(null,0,null,pin==null?"":pin.getValue()).flag(party.active()));
        });
    }
    private void form(){
        boolean settings=page==Page.SETTINGS;Room r=party.room();
        int fieldW=Math.max(50,Math.min(w-20,240));
        name=new EditBox(font,x+9,y+40,fieldW,18,Component.literal("Nome"));
        name.setMaxLength(40);name.setValue(settings&&r!=null?r.name():"Sala de "+(minecraft.player==null?"jogador":minecraft.player.getName().getString()));addRenderableWidget(name);
        capacity=new EditBox(font,x+9,y+73,64,18,Component.literal("Capacidade"));
        capacity.setMaxLength(2);capacity.setFilter(t->t.matches("[0-9]{0,2}"));capacity.setValue(settings&&r!=null?String.valueOf(r.capacity()):"8");addRenderableWidget(capacity);
        if(settings&&r!=null&&!changePin)permission=r.permission();
        Button p=button(permissionLabel(),x+9,y+118,Math.max(55,Math.min(150,w-18)),18,()->{permission=Permission.values()[(permission.ordinal()+1)%3];});
        p.setMessage(Component.literal(permissionLabel()));
        // The button updates itself when pressed without resetting the typed form.
        p.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Permitir / Aprovar / Recusar")));
        if(settings&&r!=null&&!changePin)protectedRoom=r.protectedRoom();
        Button protect=button(protectedRoom?"Senha: sim":"Senha: não",x+9,y+145,100,18,()->{protectedRoom=!protectedRoom;changePin=true;pin.active=protectedRoom;pin.visible=protectedRoom;});
        pin=new EditBox(font,x+115,y+145,Math.max(28,Math.min(90,w-124)),18,Component.literal("PIN"));
        pin.setMaxLength(6);pin.setFilter(t->t.matches("[0-9]{0,6}"));pin.setHint(Component.literal(settings?"Novo PIN":"4–6 dígitos"));pin.active=protectedRoom;pin.visible=protectedRoom;
        pin.setResponder(v->{changePin=true;});addRenderableWidget(pin);
        if(settings&&r!=null)button("Limpar fila",x+w-89,y+145,81,18,()->party.send(Command.of(Action.CLEAR)));
        button("Cancelar",x+8,y+h-24,70,18,this::back);
        button(settings?"Salvar":"Criar sala",x+w-88,y+h-24,80,18,()->{
            try{
                if(!settings&&!ready())return;
                int max=Integer.parseInt(capacity.getValue());String pass=protectedRoom?(settings&&!changePin?null:pin.getValue()):"";
                if(protectedRoom&&pass!=null&&!pass.matches("[0-9]{4,6}")){error="Senha deve ter 4 a 6 dígitos.";return;}
                submit(Command.of(settings?Action.SETTINGS:Action.CREATE).settings(name.getValue(),max,permission,pass));
            }catch(NumberFormatException e){error="Capacidade inválida.";}
        });
        formPermission=p;formProtect=protect;
    }
    private Button formPermission,formProtect,createButton,guestAction;
    private String permissionLabel(){return switch(permission){case ALLOW->"Permitir";case APPROVAL_REQUIRED->"Aprovar";case DENY->"Recusar";};}
    private void room(){
        Room r=party.room();if(r==null){page=Page.BROWSE;browser();return;}
        boolean host=party.host(),wide=w>=420;
        if(!host&&tab==Tab.REQUESTS)tab=Tab.QUEUE;
        int top=y+34;queueX=wide?x+153:x+8;
        if(host)button("⚙",x+w-52,y+5,23,18,()->{changePin=false;page(Page.SETTINGS);});
        button("Abrir player",x+8,y+h-25,83,19,()->minecraft.setScreen(SpotifyScreen.forWorld()));
        button("+ Faixa",x+95,y+h-25,58,19,()->page(Page.SUGGEST)).active=host||r.permission()!=Permission.DENY;
        button("Sair",x+w-61,y+h-25,54,19,()->page(Page.LEAVE));
        button("Salas",x+156,y+h-25,48,19,()->page(Page.BROWSE));
        if(wide)button("+ Convidar",x+8,y+h-48,137,18,()->page(Page.PEOPLE));
        int qwidth=x+w-8-queueX;
        button("Fila ("+r.queue().size()+")",queueX,top+49,65,18,()->{tab=Tab.QUEUE;offset=0;rebuildWidgets();}).active=tab!=Tab.QUEUE;
        if(host)button("Pedidos ("+r.requests().size()+")",queueX+69,top+49,78,18,()->{tab=Tab.REQUESTS;offset=0;rebuildWidgets();}).active=tab!=Tab.REQUESTS;
        if(!wide)button("Pessoas",x+w-72,top+49,64,18,()->{tab=Tab.MEMBERS;offset=0;rebuildWidgets();}).active=tab!=Tab.MEMBERS;
        if(!wide&&tab==Tab.MEMBERS)button("+",x+w-28,top+27,20,18,()->page(Page.PEOPLE));
        if(host&&wide&&qwidth>260)button("Limpar fila",x+w-75,top+49,67,18,()->party.send(Command.of(Action.CLEAR)));
        if(party.localGuest()){
            boolean configured=party.guestAudioConfigured();
            guestAction=button(configured?"Tentar áudio":"Spotify",queueX,top+27,75,18,()->{
                if(party.guestAudioConfigured()){party.retryGuestAudio();return;}
                var url=party.guestTrackUrl();
                if(url!=null)try{net.minecraft.util.Util.getPlatform().openUri(url);}
                catch(RuntimeException ex){party.notice("Não foi possível abrir o Spotify.");}
            });
            guestAction.active=configured?party.guestAudioUnavailable():party.guestTrackAvailable();
            if(!configured)guestAction.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
                Component.literal("Abre a faixa no Spotify oficial, fora do jogo e sem sincronização automática.")));
        }
        if(host){
            button("⏮",queueX,top+27,22,18,()->party.controls(Action.PREVIOUS,0));
            button(r.playing()?"Ⅱ":"▶",queueX+25,top+27,22,18,()->party.controls(r.playing()?Action.PAUSE:Action.RESUME,0));
            button("⏭",queueX+50,top+27,22,18,()->party.controls(Action.NEXT,0));
        }
        listTop=top+70;listBottom=y+h-29;
        if(wide||tab==Tab.MEMBERS){
            int mx=x+8,my=wide?top+4:listTop,mw=wide?137:w-16;
            int rows=Math.max(1,((wide?y+h-50:listBottom)-my)/26);
            int start=wide?memberOffset:offset;start=Math.max(0,Math.min(start,Math.max(0,r.members().size()-rows)));
            for(int i=start;i<Math.min(r.members().size(),start+rows);i++){
                Member m=r.members().get(i);visibleMembers.add(m);
                button("⋯",mx+mw-22,my+(i-start)*26+4,22,18,()->{selectedMember=m;page(Page.MEMBER);});
            }
        }
        if(!wide&&tab==Tab.MEMBERS)return;
        List<Entry> entries=tab==Tab.REQUESTS?r.requests():r.queue();
        int rows=Math.max(1,(listBottom-listTop)/30);offset=Math.max(0,Math.min(offset,Math.max(0,entries.size()-rows)));
        for(int i=offset;i<Math.min(entries.size(),offset+rows);i++){
            Entry e=entries.get(i);visibleEntries.add(e);int ry=listTop+(i-offset)*30;
            if(tab==Tab.REQUESTS){
                button("✓",x+w-52,ry+6,21,18,()->party.send(Command.of(Action.APPROVE).target(e.id())));
                button("×",x+w-28,ry+6,21,18,()->party.send(Command.of(Action.REJECT).target(e.id())));
            }else {
                if(host||e.addedBy().equals(party.self()))button("×",x+w-28,ry+6,21,18,()->party.send(Command.of(Action.REMOVE).target(e.id())));
                if(host){int index=i;
                    button("↑",x+w-76,ry+6,21,18,()->party.send(Command.of(Action.MOVE).target(e.id()).value(index-1))).active=i>0;
                    button("↓",x+w-52,ry+6,21,18,()->party.send(Command.of(Action.MOVE).target(e.id()).value(index+1))).active=i<entries.size()-1;
                }
            }
        }
    }
    private void people(){
        var snap=party.snapshot();if(snap==null)return;
        listTop=y+28;listBottom=y+h-28;
        int rows=Math.max(1,(listBottom-listTop)/26);
        offset=Math.max(0,Math.min(offset,Math.max(0,snap.online().size()-rows)));
        for(int i=offset;i<Math.min(snap.online().size(),offset+rows);i++){
            var m=snap.online().get(i);visiblePeople.add(m);int ry=listTop+(i-offset)*26;
            boolean friend=snap.friends().contains(m.id());
            button(friend?"− Amigo":"+ Amigo",x+w-78,ry+4,70,18,()->party.send(Command.of(friend?Action.UNFRIEND:Action.FRIEND).target(m.id())));
            if(party.active())button("Convidar",x+w-151,ry+4,69,18,()->party.send(Command.of(Action.INVITE).target(m.id())));
        }
        button("Voltar",x+8,y+h-24,70,18,this::back);
    }
    private void member(){
        var m=selectedMember;if(m==null||party.room()==null){back();return;}
        m=party.room().members().stream().filter(candidate->candidate.id().equals(selectedMember.id())).findFirst().orElse(null);
        if(m==null){back();return;}
        selectedMember=m;final Member member=m;
        if(party.host()&&!m.id().equals(party.self())){
            button("Transferir Host",x+8,y+52,Math.min(w-16,120),20,()->{party.send(Command.of(Action.TRANSFER).target(member.id()));back();}).active=m.premium()&&m.status()!=Status.RECONNECTING;
            button("Expulsar",x+8,y+76,Math.min(w-16,120),20,()->{party.send(Command.of(Action.KICK).target(member.id()));back();});
            button("Banir",x+8,y+100,Math.min(w-16,120),20,()->page(Page.BAN));
        }
        button("Voltar",x+8,y+h-25,70,19,this::back);
    }
    private void ban(){
        button("Cancelar",x+8,y+h-25,70,19,()->page(Page.MEMBER));
        button("Confirmar banimento",x+w-132,y+h-25,124,19,()->{
            if(selectedMember!=null)party.send(Command.of(Action.BAN).target(selectedMember.id()));back();
        });
    }
    private void suggestion(){
        link=new EditBox(font,x+8,y+62,w-16,20,Component.literal("Link ou URI"));
        link.setMaxLength(250);link.setHint(Component.literal("https://open.spotify.com/track/..."));addRenderableWidget(link);
        button("Voltar",x+8,y+h-25,70,19,this::back);
        button("Enviar faixa",x+w-90,y+h-25,82,19,()->{if(party.suggest(link.getValue()))back();});
    }
    private void confirmation(){
        button("Cancelar",x+8,y+h-25,70,19,this::back);
        if(page==Page.CLOSE)button("Encerrar para todos",x+w-130,y+h-25,122,19,()->party.send(Command.of(Action.CLOSE).flag(true)));
        else if(party.host()){
            button("Transferir e sair",x+8,y+50,112,20,()->party.send(Command.of(Action.LEAVE)));
            button("Encerrar sala",x+8,y+74,112,20,()->page(Page.CLOSE));
        }else button("Sair",x+w-76,y+h-25,68,19,()->party.send(Command.of(Action.LEAVE)));
    }
    private void text(GuiGraphics g,String text,int tx,int ty,int color,int max){g.drawString(font,tr(text,max),tx,ty,color,false);}
    private static final int WHITE=0xFFF3F5F6,MUTED=0xFFA7B8BF,GREEN=0xFF65D6A4;
    private void avatar(GuiGraphics g,UUID id,int ax,int ay){
        var connection=minecraft.getConnection();
        var info=connection==null?null:connection.getPlayerInfo(id);
        var skin=info==null?net.minecraft.client.resources.DefaultPlayerSkin.get(id):info.getSkin();
        net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g,skin,ax,ay,18);
    }
    private void cover(GuiGraphics g,Track t,int ax,int ay,int size){
        if(t.art()!=null&&t.art().matches("https://i\\.scdn\\.co/image/[0-9a-fA-F]{40,64}"))SpotifyModClient.spotify().loadImage(t.art());
        var id=t.art()==null?null:CoverTextures.get(t.art());
        if(id!=null)g.blit(id,ax,ay,ax+size,ay+size,0f,1f,0f,1f);
        else{g.fill(ax,ay,ax+size,ay+size,0xFF324149);g.drawCenteredString(font,"♪",ax+size/2,ay+size/2-4,MUTED);}
    }
    private static String time(long ms){return (ms/60_000)+":"+String.format(Locale.ROOT,"%02d",(ms/1000)%60);}
    @Override public void render(GuiGraphics g,int mx,int my,float delta){
        g.fill(0,0,width,height,0xB0101519);g.fill(x,y,x+w,y+h,0xFF182329);g.fill(x,y,x+w,y+1,GREEN);
        String header=switch(page){case ROOM->party.active()?party.room().name():"Salas de música";case CREATE->"Criar sala";case SETTINGS->"Configurações da sala";case JOIN->"Entrar na sala";case LEAVE->"Sair da sala";case CLOSE->"Encerrar sala";case PEOPLE->"Jogadores e amigos";case MEMBER->"Participante";case BAN->"Banir participante";case SUGGEST->"Adicionar faixa";default->"Salas de música";};
        text(g,header,x+8,y+10,WHITE,w-62);
        if(!party.available()){
            text(g,"Este servidor não oferece salas de música.",x+8,y+37,MUTED,w-16);
            text(g,"Entre em um servidor com suporte ao mod.",x+8,y+50,MUTED,w-16);
        }
        else switch(page){
            case BROWSE -> {
                if(!party.relayMessage().isBlank())text(g,party.relayMessage(),x+8,listTop+5,MUTED,w-16);
                else if(party.snapshot()==null)text(g,"Carregando salas...",x+8,listTop+5,MUTED,w-16);
                else if(visibleRooms.isEmpty())text(g,"Nenhuma sala encontrada.",x+8,listTop+5,MUTED,w-16);
                int i=0;
                for(var r:visibleRooms){int ry=listTop+i++*34;g.fill(x+5,ry,x+w-5,ry+32,0xFF253239);avatar(g,r.host(),x+10,ry+7);
                    text(g,(r.protectedRoom()?"[PIN] ":"")+r.name()+" · "+r.count()+"/"+r.capacity(),x+34,ry+4,WHITE,w-102);
                    text(g,r.hostName()+" · "+(r.playing().isEmpty()?"Sem música":r.playing()),x+34,ry+17,MUTED,w-102);}
            }
            case ROOM -> {
                Room r=party.room();if(r==null)break;
                text(g,!party.relayMessage().isBlank()?party.relayMessage():r.members().size()+"/"+r.capacity()+" · "+(r.protectedRoom()?"Protegida":"Pública")+(SpotifyModClient.spotify().hasPremium()?"":" · "+party.localAudioLabel()),x+8,y+22,MUTED,w-16);
                int top=y+34;int tw=x+w-10-queueX;
                if(r.current()!=null){
                    var track=r.current().track();cover(g,track,queueX,top+2,23);
                    text(g,track.title(),queueX+27,top+2,GREEN,tw-27);text(g,track.artist(),queueX+27,top+13,MUTED,tw-27);
                    int bx=queueX+(party.host()||party.localGuest()?77:0),bw=Math.max(1,x+w-9-bx);
                    long pos=party.position(),dur=track.durationMs();
                    g.fill(bx,top+34,bx+bw,top+37,0xFF465358);g.fill(bx,top+34,bx+(int)(bw*(pos/(double)dur)),top+37,GREEN);
                    text(g,time(pos)+" / "+time(dur),bx,top+39,MUTED,bw);
                }else text(g,"Nenhuma música · adicione pelo player",queueX,top+7,MUTED,tw);
                boolean wide=w>=420;
                int mi=0;
                for(var m:visibleMembers){int rowY=(wide?top+4:listTop)+mi++*26;avatar(g,m.id(),x+9,rowY+3);
                    text(g,(r.host().equals(m.id())?"♛ ":"")+m.name(),x+31,rowY+3,WHITE,(wide?137:w-16)-56);
                    text(g,status(m.status()),x+31,rowY+14,GREEN,(wide?137:w-16)-56);}
                int i=0;
                for(var e:visibleEntries){int ry=listTop+i*30;g.fill(queueX,ry,x+w-5,ry+28,0xFF253239);cover(g,e.track(),queueX+2,ry+4,20);
                    text(g,(tab==Tab.QUEUE?(offset+i+1)+". ":"")+e.track().title(),queueX+26,ry+3,WHITE,tw-105);
                    text(g,e.track().artist()+" · "+e.addedByName()+" · "+time(e.track().durationMs()),queueX+26,ry+15,MUTED,tw-105);i++;}
                if(visibleEntries.isEmpty()&&(wide||tab!=Tab.MEMBERS))text(g,tab==Tab.REQUESTS?"Nenhum pedido":"Fila vazia",queueX,listTop+5,MUTED,tw);
            }
            case CREATE,SETTINGS -> {
                text(g,"Nome da sala · 3–40",x+9,y+28,MUTED,w-16);text(g,"Capacidade",x+9,y+62,MUTED,w-16);
                text(g,"Permitir que outros players",x+9,y+98,MUTED,w-16);
                text(g,"adicionem músicas à fila?",x+9,y+108,MUTED,w-16);
                if(formPermission!=null)formPermission.setMessage(Component.literal(permissionLabel()));
                if(formProtect!=null)formProtect.setMessage(Component.literal(protectedRoom?"Senha: sim":"Senha: não"));
            }
            case JOIN -> {text(g,joinRoom==null?"":joinRoom.name()+" · "+joinRoom.hostName(),x+8,y+34,WHITE,w-16);text(g,party.active()?"Confirme a troca de sala.":"Informe a senha para entrar.",x+8,y+48,MUTED,w-16);}
            case PEOPLE -> {int i=0;for(var m:visiblePeople){int ry=listTop+i++*26;avatar(g,m.id(),x+9,ry+3);text(g,m.name(),x+32,ry+8,WHITE,w-(party.active()?190:110));}if(visiblePeople.isEmpty())text(g,"Nenhum outro jogador com o mod.",x+8,listTop+5,MUTED,w-16);}
            case MEMBER -> {if(selectedMember!=null)text(g,selectedMember.name()+" · "+status(selectedMember.status()),x+9,y+34,WHITE,w-16);}
            case BAN -> {
                text(g,"Banir "+(selectedMember==null?"":selectedMember.name())+"?",x+8,y+38,WHITE,w-16);
                text(g,"O jogador não poderá entrar nas suas salas futuras.",x+8,y+52,MUTED,w-16);
            }
            case SUGGEST -> {
                text(g,"Cole o link de uma faixa do Spotify.",x+8,y+34,WHITE,w-16);
                text(g,"O Host consulta a faixa e aplica a permissão da fila.",x+8,y+46,MUTED,w-16);
            }
            case LEAVE -> text(g,party.host()?"Escolha como deseja sair.":"Deseja sair da sala?",x+8,y+34,WHITE,w-16);
            case CLOSE -> text(g,"Todos serão desconectados. Confirmar?",x+8,y+34,WHITE,w-16);
        }
        if(error!=null&&!error.isBlank())text(g,error,x+8,y+h-39,0xFFFF8B80,w-16);
        super.render(g,mx,my,delta);
    }
    private static String status(Status s){return switch(s){case CONNECTED->"Conectado";case BUFFERING->"Carregando";case SYNCHRONIZING->"Sincronizando";case SYNCHRONIZED->"Sincronizado";case RECONNECTING->"Reconectando";case UNAVAILABLE->"Indisponível";case MUTED->"Silenciado";case GUEST->"Convidado";case STREAMING->"Áudio sincronizado";};}
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event){
        if(!(getFocused() instanceof EditBox)&&SpotifyKeys.Action.ROOMS.mapping.matches(event)){onClose();return true;}
        return super.keyPressed(event);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(page==Page.BROWSE||page==Page.ROOM||page==Page.PEOPLE){
            int d=vertical>0?-1:1;
            if(page==Page.ROOM&&w>=420&&mx<queueX)memberOffset=Math.max(0,memberOffset+d);else offset=Math.max(0,offset+d);
            rebuildWidgets();return true;
        }
        return super.mouseScrolled(mx,my,horizontal,vertical);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){
        if(SpotifyKeys.Action.ROOMS.mapping.matchesMouse(e)&&e.button()!=0){onClose();return true;}
        if(page==Page.ROOM&&party.host()&&party.room().current()!=null&&e.button()==0){
            int bx=queueX+77,by=y+68,bw=Math.max(1,x+w-9-bx);
            if(e.x()>=bx&&e.x()<=bx+bw&&e.y()>=by-3&&e.y()<=by+7){
                party.controls(Action.SEEK,(long)((e.x()-bx)/bw*party.room().current().track().durationMs()));return true;
            }
        }
        return super.mouseClicked(e,doubleClick);
    }
}
