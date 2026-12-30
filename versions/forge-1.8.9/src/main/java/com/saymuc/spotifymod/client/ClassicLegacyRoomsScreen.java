package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import java.util.List;
import static com.saymuc.spotifymod.party.RoomProtocol.*;

/** Version-independent room protocol; the automatic coordinator enables cross-version sessions. */
final class ClassicLegacyRoomsScreen extends LegacyScreen {
    private final PartyClient party=PartyClient.get();
    private GuiTextField text,pin,cap;
    private Permission permission=Permission.ALLOW;
    private int index,tab;
    private java.util.UUID lastRoom;
    private java.util.UUID banTarget,closeTarget;
    private boolean lastHost,lastEligible,lastAvailable,friendsOnly,showActive;
    private long lastRevision=-1;
    private int directoryY;
    private net.minecraft.client.gui.GuiButton guestAction;
    ClassicLegacyRoomsScreen(GuiScreen parent){super(parent);lastRoom=party.active()?party.room().id():null;lastHost=party.host();lastEligible=party.canCreate();}
    void build(){
        lastAvailable=party.available();guestAction=null;
        button("Voltar",width-69,4,65,this::back);
        if(!party.available()){
            button("Criar sala",Math.max(4,width/2-55),height-42,110,()->{}).enabled=false;
            return;
        }
        button("Pessoas",4,4,60,()->mc.displayGuiScreen(new People(this)));
        int x=width/2-110,y=25;
        Room r=party.room();
        if(r==null||!showActive){
            int left=Math.max(5,width/2-Math.min(330,width-12)/2),w=Math.min(330,width-12);
            button("Servidor",left,26,76,()->{friendsOnly=false;index=0;refresh();}).enabled=friendsOnly;
            button("Amigos",left+80,26,76,()->{friendsOnly=true;index=0;refresh();}).enabled=!friendsOnly;
            button("Atualizar",left+w-72,26,72,party::refresh);
            directoryY=52;int rows=Math.max(1,(height-90-directoryY)/28);
            var dirs=directories();index=Math.max(0,Math.min(index,Math.max(0,dirs.size()-rows)));
            for(int i=index;i<Math.min(dirs.size(),index+rows);i++){
                var dir=dirs.get(i);int rowY=directoryY+(i-index)*28;
                button(dir.count()>=dir.capacity()?"Lotada":"Entrar",left+w-57,rowY+2,57,()->{
                    if(dir.protectedRoom()||party.active())mc.displayGuiScreen(new JoinRoom(this,dir));
                    else party.send(Command.of(Action.JOIN).target(dir.id()).settings(null,0,null,""));
                }).enabled=dir.count()<dir.capacity();
            }
            int foot=height-63;
            button("<",left,foot,27,()->{index=Math.max(0,index-rows);refresh();});
            button(">",left+31,foot,27,()->{index=Math.min(Math.max(0,directories().size()-rows),index+rows);refresh();});
            button("Convites",left+62,foot,60,()->mc.displayGuiScreen(new Invites(this)));
            button(party.active()?"Minha sala":"+ Criar sala",left+w-100,foot,100,()->{
                if(party.active()){showActive=true;index=tab=0;refresh();}
                else mc.displayGuiScreen(new CreateRoom(this));
            }).enabled=party.active()||party.canCreate();
            return;
        }
        text=field("",x,y,220,2048);
        button("Adicionar música / link",x,y+24,220,()->{if(!party.suggest(text.getText()))message="Link Spotify inválido.";else text.setText("");});
        button("Fila",x,y+48,70,()->{tab=0;index=0;banTarget=closeTarget=null;});
        button("Membros",x+74,y+48,70,()->{tab=1;index=0;banTarget=closeTarget=null;});
        button("Pedidos",x+148,y+48,72,()->{tab=2;index=0;banTarget=closeTarget=null;});
        button("<",x,y+73,26,()->{index=Math.max(0,index-1);banTarget=closeTarget=null;});
        button(">",x+194,y+73,26,()->{index=Math.min(Math.max(0,count()-1),index+1);banTarget=closeTarget=null;});
        int bottom=height-62;
        button("Salas",4,26,60,()->{showActive=false;index=0;refresh();});
        button("Player",x,bottom-22,66,()->mc.displayGuiScreen(SharedLegacyPlayerScreen.select(this)));
        button("Sair",x+70,bottom-22,48,()->party.send(Command.of(Action.LEAVE)));
        if(party.host())button("Config.",x+122,bottom-22,98,()->mc.displayGuiScreen(new RoomConfig(this)));
        else if(party.localGuest()){
            boolean configured=party.guestAudioConfigured();
            guestAction=button(configured?"Tentar áudio":"Abrir Spotify",x+122,bottom-22,98,()->{
                if(party.guestAudioConfigured()){party.retryGuestAudio();return;}
                var uri=party.guestTrackUrl();
                if(uri!=null)try{
                    java.awt.Desktop.getDesktop().browse(uri);
                    message="Spotify externo; sem sincronização.";
                }catch(Exception ex){message="Não foi possível abrir o Spotify.";}
            });
            guestAction.enabled=configured?party.guestAudioUnavailable():party.guestTrackAvailable();
        }
        if(party.host()){
            button("Expulsar / remover",x,bottom,107,()->perform(tab==1?Action.KICK:tab==2?Action.REJECT:Action.REMOVE));
            button("Host / aprovar / ↑",x+111,bottom,109,()->perform(tab==1?Action.TRANSFER:tab==2?Action.APPROVE:Action.MOVE));
            button("Banir (2 cliques)",x,bottom+22,107,()->{if(tab!=1||index>=count())return;var target=party.room().members().get(index).id();
                if(target.equals(banTarget)){perform(Action.BAN);banTarget=null;}
                else{banTarget=target;closeTarget=null;message="Clique novamente para confirmar o banimento."; }});
            button("Encerrar (2 cliques)",x+111,bottom+22,109,()->{var target=party.room().id();if(target.equals(closeTarget)){party.send(Command.of(Action.CLOSE).flag(true));closeTarget=null;}
                else{closeTarget=target;banTarget=null;message="Clique novamente para encerrar a sala."; }});
        }else if(tab==0)button("Remover minha faixa",x,bottom+22,220,()->{if(index<count()&&party.room().queue().get(index).addedBy().equals(party.self()))perform(Action.REMOVE);});
    }
    private List<Directory> directories(){return party.snapshot()==null?List.of():party.snapshot().rooms().stream().filter(d->friendsOnly?d.friend():d.sameServer()).toList();}
    private int count(){Room r=party.room();return r==null?directories().size():tab==1?r.members().size():tab==2?r.requests().size():r.queue().size();}
    private void perform(Action action){
        Room room=party.room();if(room==null||index>=count())return;
        if(tab==1){
            Member m=room.members().get(index);if(action==Action.TRANSFER&&!m.premium()){message="O novo host precisa de Premium.";return;}
            party.send(Command.of(action).target(m.id()));
        }else{
            Entry e=(tab==2?room.requests():room.queue()).get(index);party.send(Command.of(action).target(e.id()).value(Math.max(0,index-1)));
        }
    }
    @Override public void updateScreen(){
        super.updateScreen();
        if(guestAction!=null)guestAction.enabled=party.guestAudioConfigured()?party.guestAudioUnavailable():party.guestTrackAvailable();
        Room room=party.room();java.util.UUID id=room==null?null:room.id();
        if(lastAvailable!=party.available()||!java.util.Objects.equals(id,lastRoom)||lastHost!=party.host()||lastEligible!=party.canCreate()){boolean switched=!java.util.Objects.equals(id,lastRoom);lastRoom=id;lastHost=party.host();lastEligible=party.canCreate();if(switched)showActive=id!=null;index=tab=0;banTarget=closeTarget=null;refresh();}
        var snap=party.snapshot();if(snap!=null&&snap.revision()!=lastRevision){lastRevision=snap.revision();if(!showActive)refresh();}
    }
    void drawContent(int mx,int my,float d){
        Room r=party.room();
        if(!party.available()){
            label("Este servidor não oferece salas de música.",4,height/2,Math.max(1,width-8),0xFFFFFFFF);
            return;
        }
        if(r==null||!showActive){
            heading("Salas de música");
            int left=Math.max(5,width/2-Math.min(330,width-12)/2),w=Math.min(330,width-12);
            var dirs=directories();int rows=Math.max(1,(height-90-directoryY)/28);
            for(int i=index;i<Math.min(dirs.size(),index+rows);i++){
                var a=dirs.get(i);int yy=directoryY+(i-index)*28;
                drawRect(left,yy,left+w,yy+25,0xCC202A31);
                label(a.name()+" ("+a.count()+"/"+a.capacity()+")"+(a.friend()?" • Amigo":""),left+4,yy+3,w-65,0xFFFFFFFF);
                label(a.hostName()+" · "+a.playing(),left+4,yy+14,w-65,0xFFBFC8CC);
            }
            if(dirs.isEmpty())drawCenteredString(fontRendererObj,"Nenhuma sala disponível",width/2,directoryY+10,0xFFFFFFFF);
        }else{
            int y=122;String row="";
            if(index<count())row=tab==1?r.members().get(index).name()+" · "+r.members().get(index).status():(tab==2?r.requests():r.queue()).get(index).track().title();
            label(row,width/2-105,y,210,0xFFFFFFFF);
            if(r.current()!=null)label("Tocando: "+r.current().track().title(),width/2-105,y+13,210,0xFF65D6A4);
            if(party.localGuest())label(party.localAudioLabel(),width/2-105,y+24,210,0xFFFFFFFF);
        }
    }
    static final class CreateRoom extends LegacyScreen {
        GuiTextField name,capacity,pin;Permission permission=Permission.ALLOW;boolean pending;
        CreateRoom(ClassicLegacyRoomsScreen parent){super(parent);}
        void build(){
            int x=width/2-110,y=36;name=field("Sala de "+mc.thePlayer.getName(),x,y,220,40);
            capacity=field("8",x,y+27,56,2);pin=field("",x+60,y+27,160,6);
            button("Permissão: "+permission,x,y+54,220,()->{permission=Permission.values()[(permission.ordinal()+1)%3];for(var b:buttonList)if(b.displayString.startsWith("Permissão:"))b.displayString="Permissão: "+permission;});
            button("Cancelar",x,y+81,105,this::back);
            button("Criar sala",x+110,y+81,110,()->{try{pending=PartyClient.get().send(Command.of(Action.CREATE).settings(name.getText(),Integer.parseInt(capacity.getText()),permission,pin.getText()));}catch(RuntimeException e){message="Configuração inválida.";}});
        }
        void drawContent(int mx,int my,float d){heading("Criar sala • capacidade / PIN opcional");}
        @Override public void updateScreen(){super.updateScreen();if(pending&&PartyClient.get().active()){((ClassicLegacyRoomsScreen)parent).showActive=true;back();}}
    }
    static final class JoinRoom extends LegacyScreen {
        final Directory room;GuiTextField pin;boolean pending;
        JoinRoom(ClassicLegacyRoomsScreen parent,Directory room){super(parent);this.room=room;}
        void build(){int x=width/2-110,y=45;
            pin=field("",x,y,220,6);pin.setVisible(room.protectedRoom());
            button("Cancelar",x,y+26,104,this::back);
            button("Entrar na sala",x+110,y+26,110,()->pending=PartyClient.get().send(Command.of(Action.JOIN).target(room.id()).settings(null,0,null,pin.getText()).flag(PartyClient.get().active())));
        }
        void drawContent(int mx,int my,float d){heading(room.name());}
        @Override public void updateScreen(){super.updateScreen();if(pending&&PartyClient.get().active()&&PartyClient.get().room().id().equals(room.id())){((ClassicLegacyRoomsScreen)parent).showActive=true;back();}}
    }
    static final class People extends LegacyScreen {
        int index;
        People(GuiScreen p){super(p);}
        java.util.List<Member> people(){var snap=PartyClient.get().snapshot();return snap==null?List.of():snap.online();}
        Member current(){var list=people();return index<list.size()?list.get(index):null;}
        void build(){
            int x=width/2-110,y=38;
            button("<",x,y,30,()->index=Math.max(0,index-1));button(">",x+190,y,30,()->index=Math.min(Math.max(0,people().size()-1),index+1));
            button("Adicionar / remover amigo",x,y+33,220,()->{
                var m=current();var party=PartyClient.get();if(m!=null)party.send(Command.of(party.snapshot().friends().contains(m.id())?Action.UNFRIEND:Action.FRIEND).target(m.id()));
            });
            button("Convidar para sala",x,y+57,220,()->{var m=current();if(m!=null&&PartyClient.get().active())PartyClient.get().send(Command.of(Action.INVITE).target(m.id()));});
            button("Voltar",x,y+81,220,this::back);
        }
        void drawContent(int mx,int my,float d){
            heading("Jogadores e amigos");var m=current();if(m!=null)drawCenteredString(fontRendererObj,m.name()+(PartyClient.get().snapshot().friends().contains(m.id())?" • Amigo":""),width/2,44,0xFFFFFFFF);
            else drawCenteredString(fontRendererObj,"Nenhum jogador",width/2,44,0xFFFFFFFF);
        }
    }
    static final class Invites extends LegacyScreen {
        int index;GuiTextField pin;
        Invites(GuiScreen p){super(p);}
        java.util.List<Invite> invites(){var s=PartyClient.get().snapshot();return s==null?List.of():s.invites();}
        void build(){
            int x=width/2-110,y=38;button("<",x,y,30,()->index=Math.max(0,index-1));button(">",x+190,y,30,()->index=Math.min(Math.max(0,invites().size()-1),index+1));
            pin=field("",x,y+28,220,6);
            button("Aceitar convite",x,y+54,220,()->{if(index<invites().size()){PartyClient.get().send(Command.of(Action.JOIN).target(invites().get(index).roomId()).settings(null,0,null,pin.getText()));back();}});
            button("Voltar",x,y+78,220,this::back);
        }
        void drawContent(int mx,int my,float d){heading("Convites de sala");String label=index<invites().size()?invites().get(index).name()+" / "+invites().get(index).from():"Nenhum convite";drawCenteredString(fontRendererObj,fontRendererObj.trimStringToWidth(label,154),width/2,44,0xFFFFFFFF);}
    }
    static final class RoomConfig extends LegacyScreen {
        GuiTextField name,capacity,pin;Permission permission;boolean removePin;
        RoomConfig(GuiScreen p){super(p);permission=PartyClient.get().room().permission();}
        void build(){
            var r=PartyClient.get().room();if(r==null||!PartyClient.get().host()){back();return;}
            int x=width/2-110,y=25;
            name=field(r.name(),x,y,220,40);capacity=field(Integer.toString(r.capacity()),x,y+24,60,2);pin=field("",x+64,y+24,156,6);
            button("Permissão da fila: "+permission,x,y+48,220,()->{permission=Permission.values()[(permission.ordinal()+1)%3];for(var b:buttonList)if(b.displayString.startsWith("Permissão da fila:"))b.displayString="Permissão da fila: "+permission;});
            button("Remover senha: não",x,y+72,220,()->{removePin=!removePin;for(var b:buttonList)if(b.displayString.startsWith("Remover senha:"))b.displayString="Remover senha: "+(removePin?"sim":"não");});
            button("Limpar fila",x,y+96,108,()->PartyClient.get().send(Command.of(Action.CLEAR)));
            button("Salvar",x+112,y+96,108,()->{try{String pass=removePin?"":pin.getText().isEmpty()?null:pin.getText();PartyClient.get().send(Command.of(Action.SETTINGS).settings(name.getText(),Integer.parseInt(capacity.getText()),permission,pass));back();}catch(RuntimeException e){message="Configuração inválida."; }});
            button("Voltar",x,y+120,220,this::back);
        }
        void drawContent(int mx,int my,float d){heading("Configurações da sala");}
    }
}
