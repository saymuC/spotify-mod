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
    private boolean lastHost;
    LegacyRoomsScreen(GuiScreen parent){super(parent);}
    void build(){
        button("Voltar",width-69,4,65,this::back);
        button("Relay",4,4,60,()->mc.displayGuiScreen(new Relay(this)));
        if(!party.available())return;
        int x=width/2-110,y=25;
        Room r=party.room();
        if(r==null){
            text=field("",x,y,220,64);cap=field("8",x,y+24,60,2);pin=field("",x+64,y+24,156,32);
            button("Permitir fila: "+permission,x,y+48,220,()->{permission=Permission.values()[(permission.ordinal()+1)%3];for(var b:buttonList)if(b.displayString.startsWith("Permitir fila:"))b.displayString="Permitir fila: "+permission;});
            button("Criar sala",x,y+72,107,()->{try{party.send(Command.of(Action.CREATE).settings(text.getText(),Integer.parseInt(cap.getText()),permission,pin.getText()));}catch(RuntimeException e){message="Configuração inválida.";}}).enabled=ForgeSpotifyMod.service().hasPremium();
            button("Entrar",x+111,y+72,109,()->{var dirs=directories();if(index<dirs.size())party.send(Command.of(Action.JOIN).target(dirs.get(index).id()).settings(null,0,null,pin.getText()));});
            button("<",x,y+96,32,()->{index=Math.max(0,index-1);});button(">",x+188,y+96,32,()->{index=Math.min(Math.max(0,directories().size()-1),index+1);});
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
        if(party.host()){
            button("Expulsar / remover",x,bottom,107,()->perform(tab==1?Action.KICK:tab==2?Action.REJECT:Action.REMOVE));
            button("Host / aprovar",x+111,bottom,109,()->perform(tab==1?Action.TRANSFER:tab==2?Action.APPROVE:Action.MOVE));
            button("Banir (2 cliques)",x,bottom+22,107,()->{if(tab!=1||index>=count())return;var target=party.room().members().get(index).id();
                if(target.equals(banTarget)){perform(Action.BAN);banTarget=null;}
                else{banTarget=target;closeTarget=null;message="Clique novamente para confirmar o banimento."; }});
            button("Encerrar (2 cliques)",x+111,bottom+22,109,()->{var target=party.room().id();if(target.equals(closeTarget)){party.send(Command.of(Action.CLOSE).flag(true));closeTarget=null;}
                else{closeTarget=target;banTarget=null;message="Clique novamente para encerrar a sala."; }});
        }else button("Sair da sala",x,bottom+22,220,()->party.send(Command.of(Action.LEAVE)));
    }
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
        super.updateScreen();Room room=party.room();java.util.UUID id=room==null?null:room.id();
        if(!java.util.Objects.equals(id,lastRoom)||lastHost!=party.host()){lastRoom=id;lastHost=party.host();index=tab=0;banTarget=closeTarget=null;refresh();}
    }
    void drawContent(int mx,int my,float d){
        Room r=party.room();heading(r==null?"Salas de música":r.name());
        if(!party.available()){drawCenteredString(fontRendererObj,"Configure o relay para entrar em salas.",width/2,height/2,0xFFFFFFFF);return;}
        if(r==null){
            var dirs=directories();if(index<dirs.size()){var a=dirs.get(index);drawCenteredString(fontRendererObj,fontRendererObj.trimStringToWidth(a.name()+" ("+a.count()+"/"+a.capacity()+")",154),width/2,126,0xFFFFFFFF);}
            else drawCenteredString(fontRendererObj,"Nenhuma sala",width/2,126,0xFFFFFFFF);
        }else{
            int y=122;String row="";
            if(index<count())row=tab==1?r.members().get(index).name()+" · "+r.members().get(index).status():(tab==2?r.requests():r.queue()).get(index).track().title();
            label(row,width/2-105,y,210,0xFFFFFFFF);
            if(r.current()!=null)label("Tocando: "+r.current().track().title(),width/2-105,y+13,210,0xFF65D6A4);
            if(party.localGuest())label(party.localAudioLabel(),width/2-105,y+24,210,0xFFFFFFFF);
        }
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
