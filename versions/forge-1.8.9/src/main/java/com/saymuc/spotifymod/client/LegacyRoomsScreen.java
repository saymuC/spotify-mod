package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import java.util.List;
import static com.saymuc.spotifymod.party.RoomProtocol.*;

/** Version-independent room protocol; the shared relay enables cross-version sessions. */
final class LegacyRoomsScreen extends LegacyScreen {
    private final PartyClient party=PartyClient.get();
    private GuiTextField text,pin,cap;
    private Permission permission=Permission.ALLOW;
    private int index,tab;
    private java.util.UUID lastRoom;
    private java.util.UUID banTarget,closeTarget;
    private boolean lastHost,lastEligible;
    private int directoryY;
    private net.minecraft.client.gui.GuiButton guestAction;
    LegacyRoomsScreen(GuiScreen parent){super(parent);}
    void build(){
        guestAction=null;
        button("Voltar",width-69,4,65,this::back);
        button("Conexão",4,4,60,()->mc.displayGuiScreen(new Relay(this)));
        button("Pessoas",68,4,60,()->mc.displayGuiScreen(new People(this)));
        if(!party.available())return;
        int x=width/2-110,y=25;
        Room r=party.room();
        if(r==null){
            if(party.canCreate()){
                text=field("Sala de "+mc.thePlayer.getName(),x,y,220,40);
                cap=field("8",x,y+24,60,2);pin=field("",x+64,y+24,156,6);
                button("Permitir fila: "+permission,x,y+48,220,()->{permission=Permission.values()[(permission.ordinal()+1)%3];for(var b:buttonList)if(b.displayString.startsWith("Permitir fila:"))b.displayString="Permitir fila: "+permission;});
                button("Criar sala",x,y+72,107,()->{
                    if(!party.canCreate())return;
                    try{party.send(Command.of(Action.CREATE).settings(text.getText(),Integer.parseInt(cap.getText()),permission,pin.getText()));}catch(RuntimeException e){message="Configuração inválida.";}
                });
                button("Entrar",x+111,y+72,109,this::joinSelected);
                directoryY=y+102;
            }else{
                pin=field("",x,y+24,220,6);
                button("Entrar na sala",x,y+48,220,this::joinSelected);
                directoryY=y+78;
            }
            button("<",x,directoryY-5,32,()->{index=Math.max(0,index-1);});
            button(">",x+188,directoryY-5,32,()->{index=Math.min(Math.max(0,directories().size()-1),index+1);});
            button("Convites",x+60,directoryY+20,100,()->mc.displayGuiScreen(new Invites(this)));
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
        button("Player",x,bottom-22,66,()->mc.displayGuiScreen(new LegacyPlayerScreen(this)));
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
    private void joinSelected(){var dirs=directories();if(index<dirs.size())party.send(Command.of(Action.JOIN).target(dirs.get(index).id()).settings(null,0,null,pin.getText()));}
    private List<Directory> directories(){return party.snapshot()==null?List.of():party.snapshot().rooms();}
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
        if(!java.util.Objects.equals(id,lastRoom)||lastHost!=party.host()||lastEligible!=party.canCreate()){lastRoom=id;lastHost=party.host();lastEligible=party.canCreate();index=tab=0;banTarget=closeTarget=null;refresh();}
    }
    void drawContent(int mx,int my,float d){
        Room r=party.room();
        if(!party.available()){drawCenteredString(fontRendererObj,"Serviço de salas indisponível neste servidor.",width/2,height/2,0xFFFFFFFF);return;}
        if(r==null){
            if(!party.canCreate())label("Premium apenas para criar salas. PIN opcional:",width/2-110,34,220,0xFFBFC8CC);
            var dirs=directories();if(index<dirs.size()){var a=dirs.get(index);drawCenteredString(fontRendererObj,fontRendererObj.trimStringToWidth(a.name()+" ("+a.count()+"/"+a.capacity()+")",154),width/2,directoryY,0xFFFFFFFF);}
            else drawCenteredString(fontRendererObj,"Nenhuma sala",width/2,directoryY,0xFFFFFFFF);
        }else{
            int y=122;String row="";
            if(index<count())row=tab==1?r.members().get(index).name()+" · "+r.members().get(index).status():(tab==2?r.requests():r.queue()).get(index).track().title();
            label(row,width/2-105,y,210,0xFFFFFFFF);
            if(r.current()!=null)label("Tocando: "+r.current().track().title(),width/2-105,y+13,210,0xFF65D6A4);
            if(party.localGuest())label(party.localAudioLabel(),width/2-105,y+24,210,0xFFFFFFFF);
        }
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
    static final class Relay extends LegacyScreen{
        GuiTextField url,key;
        Relay(GuiScreen parent){super(parent);}
        void build(){
            int x=width/2-110;url=field(PartyClient.get().relayUrl(),x,32,220,512);key=field("",x,61,220,256);
            button("Salvar relay",x,90,220,()->{try{PartyClient.get().configureRelay(url.getText(),key.getText());back();}catch(Exception e){message="Configuração inválida; verifique o endereço e a chave.";}});
            button("Voltar",x,114,220,this::back);
        }
        void drawContent(int x,int y,float d){heading("Relay de salas");label("Endereço HTTPS / chave de acesso",width/2-110,19,220,0xFFFFFFFF);}
    }
}
