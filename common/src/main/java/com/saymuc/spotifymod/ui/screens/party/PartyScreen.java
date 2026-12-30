package com.saymuc.spotifymod.ui.screens.party;

import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.*;
import com.saymuc.spotifymod.ui.theme.Theme;
import static com.saymuc.spotifymod.ui.screens.party.PartyView.*;
import java.util.*;

/** Retained shared Party screen. Input callbacks are the only source of commands. */
public final class PartyScreen extends UiNode {
    private enum Page { BROWSE, ACTIVE, CREATE, SETTINGS, JOIN, PEOPLE, INVITES, MEMBER, SUGGEST, SEEK, LEAVE, CONFIRM }
    private enum Tab { QUEUE, MEMBERS, REQUESTS }
    private final Actions actions;
    private State state;
    private Page page=Page.BROWSE, returnPage=Page.BROWSE;
    private Tab tab=Tab.QUEUE;
    private boolean friendsOnly, pinChanged;
    private static final Set<Action> HOST_ONLY=Collections.unmodifiableSet(EnumSet.of(Action.SETTINGS,Action.CLOSE,Action.CLEAR,Action.MOVE,Action.APPROVE,Action.REJECT,Action.KICK,Action.TRANSFER,Action.BAN));
    private long directoryOffset;
    private Button serverTab, friendsTab, queueTab, membersTab, requestsTab, invitesButton;
    private String query="", message="";
    private UUID pending;
    private long pendingAt;
    private Action pendingAction;
    private Row selected;
    private Intent confirm;
    private String confirmLabel;
    private TextField name,capacity,pin;
    private Permission permission;
    private Toggle protection;
    private final Label heading=new Label("Salas de música",Label.Role.HEADING).fit();
    private final Label status=new Label("",Label.Role.MUTED).fit();
    private final Button close;
    private UiNode body;
    private VirtualList list, memberList;
    private List<Row> memberRows=Collections.emptyList();
    private List<Row> rows=Collections.emptyList();
    private Label current, artist, audio, count, empty, timeline, summary;
    private ProgressBar progress;
    private ImageTile cover;
    private Button create, guest, pause;
    private UUID knownRoom;
    private boolean builtHost, builtAvailable, builtGuest, builtConfigured;
    private Permission builtPermission;
    private String builtName="";
    public PartyScreen(Actions actions,State initial){
        this.actions=Objects.requireNonNull(actions);state=Objects.requireNonNull(initial);
        knownRoom=state.room;page=state.room==null?Page.BROWSE:Page.ACTIVE;close=button("Fechar",Button.Kind.SECONDARY,actions::close);
        add(heading);add(close);add(status);build();
    }
    public String pageName(){return page.name();}
    public boolean pending(){return pending!=null;}
    @Override protected void layoutChildren(){
        Rect r=bounds().inset(6);int w=Math.min(page==Page.BROWSE||page==Page.ACTIVE?780:420,r.width),h=r.height;
        Rect a=new Rect(r.x+(r.width-w)/2,r.y+(r.height-h)/2,w,h);
        int head=Math.min(26,h),foot=Math.min(16,Math.max(0,h-head));
        int cw=Math.min(64,a.width);
        heading.layout(new Rect(a.x,a.y,Math.max(0,a.width-cw-4),head));
        close.layout(new Rect(a.right()-cw,a.y,cw,head));
        status.layout(new Rect(a.x,a.bottom()-foot,a.width,foot));
        if(body!=null)body.layout(new Rect(a.x,a.y+head, a.width,Math.max(0,a.height-head-foot)));
    }
    @Override protected void draw(UiRenderBackend b,Theme t){if(!b.nativeControls())b.rect(bounds(),t.background);}
    private Button button(String text,Button.Kind kind,Runnable run){return new Button(text,kind,run);}
    private Button button(String text,Runnable run){return button(text,Button.Kind.SECONDARY,run);}
    private Label label(String text){return new Label(text,Label.Role.BODY).fit();}
    private static Flex row(UiNode... nodes){Flex f=new Flex(true,0,4);for(UiNode n:nodes)f.add(n);return f;}
    private static Flex column(UiNode... nodes){Flex f=new Flex(false,0,3);for(UiNode n:nodes)f.add(n);return f;}
    private void go(Page next){if(page==Page.BROWSE&&list!=null)directoryOffset=list.offset();page=next;message="";build();}
    private void back(){go(state.room==null?Page.BROWSE:Page.ACTIVE);}
    private void setBody(UiNode n){if(body!=null)remove(body);body=n;add(n);}
    private void resetWidgets(){list=memberList=null;rows=memberRows=Collections.emptyList();current=artist=audio=count=empty=timeline=summary=null;serverTab=friendsTab=queueTab=membersTab=requestsTab=invitesButton=null;progress=null;cover=null;create=guest=pause=null;}
    private void build(){
        resetWidgets();builtHost=state.host;builtAvailable=state.available;builtGuest=state.guest;
        builtConfigured=state.guestConfigured;builtPermission=state.permission;builtName=state.name;
        heading.setText("Salas de música");
        if(!state.available){
            Label unavailable=label("Serviço de salas indisponível.");
            Button retry=button("Atualizar",actions::refresh);
            setBody(new UiNode(){
                {add(unavailable);add(retry);}
                @Override protected void layoutChildren(){
                    Rect r=bounds();int w=Math.min(240,r.width),x=r.x+(r.width-w)/2,y=r.y+Math.max(0,(r.height-46)/2);
                    unavailable.layout(new Rect(x,y,w,18));retry.layout(new Rect(x,y+22,w,22));
                }
                @Override protected void draw(UiRenderBackend b,Theme t){}
            });refreshStatus();return;
        }
        switch(page){
            case BROWSE: browser();break;
            case ACTIVE: active();break;
            case CREATE: case SETTINGS: form();break;
            case PEOPLE: people();break;
            case INVITES: invites();break;
            case JOIN: join();break;
            case MEMBER: member();break;
            case SUGGEST: suggest();break;
            case SEEK: seekForm();break;
            case LEAVE: leaveForm();break;
            case CONFIRM: confirmation();break;
            default:throw new IllegalStateException();
        }
        refreshStatus();
    }
    private void refreshStatus(){status.setText(pending!=null?"Aguardando resposta…":!message.isEmpty()?message:state.connection.isEmpty()?(state.room!=null?"Conectado à sala":""):state.connection);}
    private void browser(){
        serverTab=button("Servidor",()->{if(friendsOnly){friendsOnly=false;list.scrollTo(0);filterRows();}});
        friendsTab=button("Amigos",()->{if(!friendsOnly){friendsOnly=true;list.scrollTo(0);filterRows();}});
        TextField search=new TextField(80,false,c->true,v->{query=v;list.scrollTo(0);filterRows();});
        search.setValue(query);search.setPlaceholder("Buscar sala ou anfitrião");
        create=button(state.room==null?"+ Criar sala":"Minha sala",Button.Kind.PRIMARY,()->{
            if(state.room!=null)go(Page.ACTIVE);else if(state.ready){permission=Permission.ALLOW;go(Page.CREATE);}
        });
        empty=new Label("",Label.Role.MUTED);
        invitesButton=button("Convites ("+state.invites.size()+")",()->go(Page.INVITES));
        list=new VirtualList(38,0,i->roomRow(rows.get(i)));
        // Fixed header and scrollable directory, footer controls always visible.
        setBody(section(row(serverTab,friendsTab,button("Jogadores",()->go(Page.PEOPLE)),invitesButton),
                search,empty,list,row(button("Atualizar",actions::refresh),create)));
        filterRows();list.scrollTo(directoryOffset);updateControls();
    }
    private UiNode section(UiNode tabs,UiNode search,UiNode hint,UiNode items,UiNode footer){
        return new UiNode(){
            {add(tabs);add(search);add(hint);add(items);add(footer);}
            @Override protected void layoutChildren(){
                Rect r=bounds();int bar=Math.min(22,r.height/4),hintH=Math.min(14,r.height/8);
                tabs.layout(new Rect(r.x,r.y,r.width,bar));
                search.layout(new Rect(r.x,r.y+bar+2,r.width,bar));
                hint.layout(new Rect(r.x,r.y+2*bar+4,r.width,hintH));
                footer.layout(new Rect(r.x,r.bottom()-bar,r.width,bar));
                int top=r.y+2*bar+hintH+5;
                items.layout(new Rect(r.x,top,r.width,Math.max(0,r.bottom()-bar-top-2)));
            }
            @Override protected void draw(UiRenderBackend b,Theme t){}
        };
    }
    private UiNode roomRow(Row r){
        Button join=button(r.full?"Lotada":"Entrar",Button.Kind.PRIMARY,()->{selected=r;returnPage=Page.BROWSE;if(r.locked||state.room!=null)go(Page.JOIN);else joinRoom("");});
        join.setEnabled(!r.full&&!Objects.equals(state.room,r.id));
        Flex labels=column(label(r.title),new Label(r.detail,Label.Role.MUTED).fit());labels.setWeight(3);
        return card(row(labels,join));
    }
    private UiNode card(UiNode content){Surface panel=new Surface(Surface.Kind.PANEL,3);panel.add(content);return panel;}
    private void filterRows(){
        List<Row> next=new ArrayList<>();String match=query.toLowerCase(Locale.ROOT);
        for(Row r:state.rooms)if((friendsOnly?r.friend:r.server)&&(r.title+" "+r.detail).toLowerCase(Locale.ROOT).contains(match))next.add(r);
        replaceRows(next);serverTab.setSelected(!friendsOnly);friendsTab.setSelected(friendsOnly);empty.setText((friendsOnly?"Amigos":"Servidor")+" · "+rows.size()+" salas"+(rows.isEmpty()?" · Nenhuma encontrada":""));
    }
    private void replaceRows(List<Row> next){if(!rows.equals(next)){rows=new ArrayList<>(next);list.refresh(rows.size());}}
    private void active(){
        if(state.room==null){go(Page.BROWSE);return;}
        heading.setText(state.name);
        if(!state.host&&tab==Tab.REQUESTS)tab=Tab.QUEUE;
        current=new Label("",Label.Role.HEADING).fit();artist=label("");audio=new Label("",Label.Role.MUTED).fit();count=new Label("",Label.Role.MUTED).fit();
        progress=new ProgressBar();
        UiNode transport;
        if(state.host){
            pause=button("Pausar",()->actions.control(state.playing?Action.PAUSE:Action.RESUME,0));
            transport=row(button("Anterior",()->actions.control(Action.PREVIOUS,0)),pause,
                    button("Próxima",()->actions.control(Action.NEXT,0)),button("Posição",()->go(Page.SEEK)));
        }else if(state.guest){
            guest=button(state.guestConfigured?"Tentar áudio":"Abrir Spotify",actions::guestAudio);
            transport=row(guest,button("Abrir player",actions::player));
        }else transport=button("Abrir player",actions::player);
        queueTab=button("Fila",()->selectTab(Tab.QUEUE));membersTab=button("Pessoas",()->selectTab(Tab.MEMBERS));requestsTab=button("Pedidos",()->selectTab(Tab.REQUESTS));
        UiNode tabs=state.host?row(queueTab,membersTab,requestsTab,button("Config.",()->go(Page.SETTINGS)),button("Convidar",()->go(Page.PEOPLE))):row(queueTab,membersTab,button("Convidar",()->go(Page.PEOPLE)));
        list=new VirtualList(38,0,i->activeRow(rows.get(i),i));
        memberList=new VirtualList(38,0,i->memberRow(memberRows.get(i)));
        Button add=button("+ Faixa",Button.Kind.PRIMARY,()->go(Page.SUGGEST));
        add.setEnabled(state.host||state.permission!=Permission.DENY);
        UiNode footer=row(button("Salas",()->go(Page.BROWSE)),button("Abrir player",actions::player),add,button("Sair",()->go(Page.LEAVE)));
        cover=new ImageTile(state.image);
        timeline=new Label("",Label.Role.MUTED).fit();summary=new Label("",Label.Role.MUTED).fit();
        UiNode info=new UiNode(){
            {add(cover);add(current);add(artist);add(count);add(audio);add(progress);add(timeline);add(transport);}
            @Override protected void layoutChildren(){
                Rect r=bounds().inset(4);
                int buttonH=Math.min(22,r.height/3),metaH=Math.min(50,Math.max(0,r.height-buttonH-15));
                int art=Math.min(42,Math.min(metaH,r.width/4));
                cover.layout(new Rect(r.x,r.y,art,art));
                int tx=r.x+art+4,tw=Math.max(0,r.right()-tx);
                int titleH=Math.min(20,metaH),line=Math.max(0,(metaH-titleH)/2);
                current.layout(new Rect(tx,r.y,tw,titleH));
                artist.layout(new Rect(tx,r.y+titleH,tw,line));
                int countW=Math.min(94,tw/2);
                count.layout(new Rect(tx,r.y+titleH+line,countW,line));
                audio.layout(new Rect(tx+countW,r.y+titleH+line,tw-countW,line));
                int timeW=Math.min(76,r.width/3);
                progress.layout(new Rect(r.x,r.y+metaH,Math.max(0,r.width-timeW-4),14));
                timeline.layout(new Rect(r.right()-timeW,r.y+metaH,timeW,14));
                transport.layout(new Rect(r.x,r.bottom()-buttonH,r.width,buttonH));
            }
            @Override protected void draw(UiRenderBackend b,Theme t){if(b.nativeControls())b.rect(bounds(),0x99202a31);else b.roundedRect(bounds(),t.radius,t.surface);}
        };
        // The player and queue are side by side on wide screens; stack on small screens.
        setBody(new UiNode(){
            {add(info);add(tabs);add(summary);add(memberList);add(list);add(footer);}
            @Override protected void layoutChildren(){
                Rect r=bounds();int bar=Math.min(22,r.height/5);
                boolean wide=r.width>=600;
                int left=wide?Math.min(300,r.width*2/5):0;
                int ih=wide?Math.min(100,Math.max(0,r.height-bar-4)):Math.min(96,Math.max(0,r.height-3*bar));
                info.layout(new Rect(r.x,r.y,wide?left-4:r.width,ih));
                int qx=r.x+left,qw=r.width-left,qy=wide?r.y:r.y+ih+3;
                tabs.layout(new Rect(qx,qy,qw,bar));
                footer.layout(new Rect(r.x,r.bottom()-bar,r.width,bar));
                int sh=Math.min(14,Math.max(0,r.bottom()-bar-qy-bar));
                summary.layout(new Rect(qx,qy+bar+2,qw,sh));
                int y=qy+bar+sh+4,h=Math.max(0,r.bottom()-bar-y-2);
                boolean side=wide&&tab!=Tab.MEMBERS;
                memberList.setVisible(side);
                if(side)memberList.layout(new Rect(r.x,r.y+ih+4,left-4,Math.max(0,r.bottom()-bar-r.y-ih-6)));
                list.layout(new Rect(qx,y,qw,h));
            }
            @Override protected void draw(UiRenderBackend b,Theme t){}
        });
        activeRows();updateControls();
    }
    private void selectTab(Tab t){if(tab!=t){tab=t;invalidateLayout();list.scrollTo(0);list.refresh(0);rows=Collections.emptyList();activeRows();}}
    private void activeRows(){
        replaceRows(tab==Tab.MEMBERS?state.members:tab==Tab.REQUESTS?state.requests:state.queue);
        if(!memberRows.equals(state.members)){memberRows=new ArrayList<>(state.members);memberList.refresh(memberRows.size());}
        queueTab.setLabel("Fila ("+state.queue.size()+")");membersTab.setLabel("Pessoas ("+state.members.size()+")");requestsTab.setLabel("Pedidos ("+state.requests.size()+")");
        queueTab.setSelected(tab==Tab.QUEUE);membersTab.setSelected(tab==Tab.MEMBERS);requestsTab.setSelected(tab==Tab.REQUESTS);
        summary.setText(rows.isEmpty()?"Nenhum item":state.host?"Você é o anfitrião":"Participante");
    }
    private UiNode memberRow(Row r){
        Flex labels=column(label(r.title),new Label(r.detail,Label.Role.MUTED).fit());labels.setWeight(2);
        return card(row(labels,button("…",()->{selected=r;go(Page.MEMBER);})));
    }
    private UiNode activeRow(Row r,int index){
        Flex labels=column(label(r.title),new Label(r.detail,Label.Role.MUTED).fit());labels.setWeight(3);
        if(!r.image.isEmpty()){labels.setWeight(5);Flex withArt=row(new ImageTile(r.image),labels);withArt.setWeight(3);labels=withArt;}
        if(tab==Tab.MEMBERS)return memberRow(r);
        if(tab==Tab.REQUESTS)return card(row(labels,button("Aprovar",()->send(new Intent(Action.APPROVE).target(r.id))),button("Recusar",()->send(new Intent(Action.REJECT).target(r.id)))));
        if(state.host){
            Button up=button("Subir",()->send(new Intent(Action.MOVE).target(r.id).value(index-1)));
            Button down=button("Descer",()->send(new Intent(Action.MOVE).target(r.id).value(index+1)));
            up.setEnabled(index>0);down.setEnabled(index<rows.size()-1);
            return card(row(labels,up,down,button("Remover",()->send(new Intent(Action.REMOVE).target(r.id)))));
        }
        return card(r.owner?row(labels,button("Remover",()->send(new Intent(Action.REMOVE).target(r.id)))):labels);
    }
    private void form(){
        boolean settings=page==Page.SETTINGS;
        if(settings&&!state.host){back();return;}
        heading.setText(settings?"Configurações da sala":"Criar sala");
        permission=settings?state.permission:Permission.ALLOW;pinChanged=false;
        name=new TextField(40,false,c->true,v->{});
        String initial=settings?state.name:"Sala de "+state.playerName;
        name.setValue(initial.substring(0,initial.offsetByCodePoints(0,Math.min(40,initial.codePointCount(0,initial.length())))));
        capacity=new TextField(2,false,c->c>='0'&&c<='9',v->{});capacity.setValue(settings?Integer.toString(state.capacity):"8");
        pin=new TextField(6,true,c->c>='0'&&c<='9',v->pinChanged=true);
        protection=new Toggle("Proteger sala com PIN",settings&&state.locked,v->{pinChanged=true;pin.setVisible(v);});
        pin.setVisible(protection.checked());
        ScrollColumn form=new ScrollColumn();
        form.append(label("Nome da sala · 3–40"),18);form.append(name,28);
        form.append(label("Capacidade · 2–32"),18);form.append(capacity,28);
        form.append(label("Permissão para adicionar músicas"),18);
        Button[] holder={null};holder[0]=button(permissionLabel(),()->{permission=Permission.values()[(permission.ordinal()+1)%3];holder[0].setLabel(permissionLabel());});
        form.append(holder[0],28);form.append(protection,28);form.append(pin,28);
        if(settings)form.append(button("Limpar fila",Button.Kind.DANGER,()->ask("Limpar toda a fila?",new Intent(Action.CLEAR),Page.SETTINGS)),28);
        setBody(formWithFooter(form,button("Cancelar",this::back),button(settings?"Salvar":"Criar sala",Button.Kind.PRIMARY,()->submitForm(settings))));
    }
    private String permissionLabel(){return permission==Permission.ALLOW?"Permitir":permission==Permission.APPROVAL_REQUIRED?"Aprovar primeiro":"Recusar";}
    private void submitForm(boolean settings){
        if(settings&&!state.host||!settings&&!state.ready){fail("Ação indisponível.");return;}
        int cap;try{cap=Integer.parseInt(capacity.value());}catch(NumberFormatException e){fail("Capacidade inválida.");return;}
        String n=name.value().trim();if(n.codePointCount(0,n.length())<3||cap<2||cap>32||settings&&cap<state.occupancy){fail("Nome ou capacidade inválidos.");return;}
        String code=protection.checked()?(settings&&!pinChanged?null:pin.value()):"";
        if(protection.checked()&&code!=null&&!code.matches("[0-9]{4,6}")){fail("PIN deve ter 4–6 dígitos.");return;}
        send(new Intent(settings?Action.SETTINGS:Action.CREATE).settings(n,cap,permission,code));
    }
    private UiNode formWithFooter(UiNode form,UiNode... buttons){
        Flex footer=row(buttons);
        return new UiNode(){
            {add(form);add(footer);}
            @Override protected void layoutChildren(){Rect r=bounds();int bar=Math.min(28,r.height/3);
                form.layout(new Rect(r.x,r.y,r.width,Math.max(0,r.height-bar-4)));
                footer.layout(new Rect(r.x,r.bottom()-bar,r.width,bar));}
            @Override protected void draw(UiRenderBackend b,Theme t){}
        };
    }
    private void join(){
        heading.setText("Entrar na sala");if(selected==null){go(Page.BROWSE);return;}
        ScrollColumn form=new ScrollColumn();form.append(label(selected.title),24);
        form.append(label(state.room==null?"Confirme a entrada.":"Confirme a troca de sala."),24);
        pin=new TextField(6,true,c->c>='0'&&c<='9',v->{});
        if(selected.locked||returnPage==Page.INVITES){form.append(label(selected.locked?"PIN · 4–6 dígitos":"PIN (se protegido)"),18);form.append(pin,28);}
        setBody(formWithFooter(form,button("Cancelar",()->go(returnPage==Page.INVITES?Page.INVITES:Page.BROWSE)),button("Entrar",Button.Kind.PRIMARY,()->joinRoom(pin.value()))));
    }
    private void joinRoom(String code){
        if(selected==null||selected.full||Objects.equals(selected.id,state.room)){fail("Sala indisponível.");return;}
        if((selected.locked||!code.isEmpty())&&!code.matches("[0-9]{4,6}")){fail("PIN deve ter 4–6 dígitos.");return;}
        send(new Intent(Action.JOIN).target(selected.id).settings(null,0,null,code).flag(state.room!=null));
    }
    private void people(){
        heading.setText("Jogadores e amigos");
        list=new VirtualList(38,0,i->{Row r=rows.get(i);UiNode l=column(label(r.title),new Label(r.detail,Label.Role.MUTED).fit());l.setWeight(2);
            Button friend=button(r.friend?"Remover amigo":"+ Amigo",()->send(new Intent(r.friend?Action.UNFRIEND:Action.FRIEND).target(r.id)));
            if(r.owner)return card(l);
            return card(state.room==null?row(l,friend):row(l,friend,button("Convidar",()->send(new Intent(Action.INVITE).target(r.id)))));});
        setBody(formWithFooter(list,button("Voltar",this::back)));replaceRows(state.people);
    }
    private void invites(){
        heading.setText("Convites");
        list=new VirtualList(38,0,i->{Row r=rows.get(i);UiNode l=column(label(r.title),new Label(r.detail,Label.Role.MUTED).fit());l.setWeight(3);
            return card(row(l,button("Aceitar",()->{selected=r;returnPage=Page.INVITES;go(Page.JOIN);})));});
        setBody(formWithFooter(list,button("Voltar",()->go(Page.BROWSE))));replaceRows(state.invites);
    }
    private void member(){
        if(selected==null){back();return;}
        Row live=null;for(Row member:state.members)if(member.id.equals(selected.id)){live=member;break;}
        if(live==null){back();return;}selected=live;
        heading.setText("Participante");ScrollColumn form=new ScrollColumn();
        form.append(label(selected.title),24);form.append(label(selected.detail),24);
        if(state.host&&!selected.owner){
            Button transfer=button("Transferir host",()->ask("Transferir a sala para "+selected.title+"?",new Intent(Action.TRANSFER).target(selected.id),Page.MEMBER));
            transfer.setEnabled(selected.eligible);form.append(transfer,28);
            form.append(button("Expulsar",Button.Kind.DANGER,()->ask("Expulsar "+selected.title+"?",new Intent(Action.KICK).target(selected.id),Page.MEMBER)),28);
            form.append(button("Banir",Button.Kind.DANGER,()->ask("Banir "+selected.title+" das suas salas?",new Intent(Action.BAN).target(selected.id),Page.MEMBER)),28);
        }
        form.append(button("Convidar jogadores",()->go(Page.PEOPLE)),28);
        setBody(formWithFooter(form,button("Voltar",this::back)));
    }
    private void suggest(){
        heading.setText("Adicionar faixa");ScrollColumn form=new ScrollColumn();
        TextField link=new TextField(250,false,c->true,v->{});
        form.append(label("Link ou URI da faixa Spotify"),24);form.append(link,28);
        setBody(formWithFooter(form,button("Voltar",this::back),button("Enviar faixa",Button.Kind.PRIMARY,()->{
            if(pending!=null||state.room==null||!state.host&&state.permission==Permission.DENY)return;if(actions.suggest(link.value()))back();else fail("Não foi possível enviar a faixa.");
        })));
    }
    private void seekForm(){
        heading.setText("Posição da faixa");
        ScrollColumn form=new ScrollColumn();
        TextField seconds=new TextField(7,false,c->c>='0'&&c<='9',v->{});
        seconds.setValue(Long.toString(Math.max(0,state.position/1000)));
        form.append(label("Posição em segundos"),24);form.append(seconds,28);
        setBody(formWithFooter(form,button("Cancelar",this::back),button("Aplicar",()->{
            try{long ms=Long.parseLong(seconds.value())*1000;if(ms>state.duration){fail("Posição fora da faixa.");return;}if(actions.control(Action.SEEK,ms))back();}catch(NumberFormatException e){fail("Posição inválida.");}
        })));
    }
    private void leaveForm(){
        heading.setText("Sair da sala");
        ScrollColumn form=new ScrollColumn();form.append(label("Sair da sala? Fechar a janela não encerra a sessão."),28);
        form.append(button(state.host?"Transferir e sair":"Confirmar saída",Button.Kind.DANGER,()->ask("Confirma sair?",new Intent(Action.LEAVE),Page.ACTIVE)),28);
        if(state.host)form.append(button("Encerrar para todos",Button.Kind.DANGER,()->ask("Todos serão desconectados.",new Intent(Action.CLOSE).flag(true),Page.ACTIVE)),28);
        setBody(formWithFooter(form,button("Cancelar",this::back)));
    }
    private void ask(String question,Intent intent,Page source){confirm=intent;confirmLabel=question;returnPage=source;go(Page.CONFIRM);}
    private void confirmation(){
        heading.setText("Confirmar ação");ScrollColumn form=new ScrollColumn();form.append(label(confirmLabel),28);
        setBody(formWithFooter(form,button("Cancelar",()->go(returnPage)),button("Confirmar",Button.Kind.DANGER,()->send(confirm))));
    }
    private void fail(String text){message=text;refreshStatus();}
    private void send(Intent intent){
        if(pending!=null||!state.available)return;
        if(HOST_ONLY.contains(intent.action)&&!state.host){fail("Ação exclusiva do anfitrião.");return;}
        // The server remains the authority; stale or unauthorized actions still undergo original validation.
        UUID id=actions.send(intent);
        if(id==null){fail("Não foi possível enviar o comando.");return;}
        pending=id;pendingAction=intent.action;pendingAt=System.nanoTime();message="";refreshStatus();
    }
    public void update(State next){
        state=Objects.requireNonNull(next);
        if(pending!=null&&pending.equals(next.response)){
            Action completed=pendingAction;pending=null;
            message=next.error==null?"":next.error;
            if(message.isEmpty()&&(completed==Action.SETTINGS||page==Page.CONFIRM)){page=next.room==null?Page.BROWSE:Page.ACTIVE;build();}
        }
        if(pending!=null&&System.nanoTime()-pendingAt>8_000_000_000L){pending=null;message="Sem resposta. Tente novamente.";}
        if(!Objects.equals(knownRoom,next.room)){if(page==Page.BROWSE&&list!=null)directoryOffset=list.offset();knownRoom=next.room;pending=null;page=next.room==null?Page.BROWSE:Page.ACTIVE;tab=Tab.QUEUE;build();}
        else if(builtAvailable!=next.available){if(!next.available){pending=null;page=Page.BROWSE;}build();}
        else if(page==Page.ACTIVE&&(builtHost!=next.host||builtGuest!=next.guest||builtConfigured!=next.guestConfigured||builtPermission!=next.permission||!Objects.equals(builtName,next.name)))build();
        else if((page==Page.SETTINGS||page==Page.MEMBER||page==Page.CONFIRM||page==Page.SEEK)&&builtHost&&!next.host){back();}
        if(page==Page.MEMBER&&selected!=null){boolean found=false;for(Row m:next.members)if(m.id.equals(selected.id)){found=true;break;}if(!found)back();}
        if(next.available&&list!=null){
            if(page==Page.BROWSE)filterRows();else if(page==Page.ACTIVE)activeRows();else if(page==Page.PEOPLE)replaceRows(next.people);else if(page==Page.INVITES)replaceRows(next.invites);
        }
        updateControls();refreshStatus();
    }
    private static String time(long ms){long sec=Math.max(0,ms/1000);return (sec/60)+":"+(sec%60<10?"0":"")+(sec%60);}
    private void updateControls(){
        if(invitesButton!=null)invitesButton.setLabel("Convites ("+state.invites.size()+")");
        if(create!=null){create.setEnabled(state.room!=null||state.ready);create.setLabel(state.room==null?"+ Criar sala":"Minha sala");}
        if(current!=null){current.setText(state.title.isEmpty()?"Nenhuma música":state.title);}
        if(artist!=null)artist.setText(state.artist);
        if(audio!=null)audio.setText(state.audio);
        if(count!=null)count.setText(state.occupancy+"/"+state.capacity+" · "+(state.locked?"PIN":"Pública"));
        if(timeline!=null)timeline.setText(time(state.position)+" / "+time(state.duration));
        if(cover!=null)cover.setImage(state.image);
        if(progress!=null)progress.setProgress(state.duration<=0?0:state.position/(double)state.duration);
        if(pause!=null)pause.setLabel(state.playing?"Pausar":"Retomar");
        if(guest!=null)guest.setEnabled(state.guestConfigured?state.guestRetry:state.guestTrack);
    }
}
