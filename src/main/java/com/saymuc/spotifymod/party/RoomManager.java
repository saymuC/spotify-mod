package com.saymuc.spotifymod.party;

import static com.saymuc.spotifymod.party.RoomProtocol.*;
import java.util.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.util.function.LongSupplier;

/** Server authority. All commands are atomic, using a monotonic clock and bounded session state. */
public final class RoomManager {
    public static final long GRACE_MS=30_000, KICK_MS=10_000, SUGGEST_MS=30_000;
    public static final int MAX_QUEUE=100, MAX_REQUESTS=50, MAX_ROOMS=128;
    private final LongSupplier clock;
    private final RoomBans bans;
    private final Map<UUID,Session> sessions=new LinkedHashMap<>();
    private final Map<UUID,LinkedHashSet<UUID>> savedFriends=new LinkedHashMap<>();
    private final Map<UUID,ActiveRoom> rooms=new LinkedHashMap<>();
    private final Map<UUID,String> notices=new HashMap<>();
    private long revision;
    private final Set<UUID> dirty=new HashSet<>();
    private static final SecureRandom RANDOM=new SecureRandom();
    private record Pin(byte[] salt,byte[] hash) {
        static Pin create(String str) {
            if(str==null||str.isEmpty())return null;
            require(str.matches("[0-9]{4,6}"),"Senha deve ter 4 a 6 dígitos.");
            byte[] salt=new byte[16];RANDOM.nextBytes(salt);return new Pin(salt,derive(str,salt));
        }
        boolean matches(String str){return str!=null&&str.matches("[0-9]{4,6}")&&MessageDigest.isEqual(hash,derive(str,salt));}
        private static byte[] derive(String str,byte[] salt){
            PBEKeySpec spec=new PBEKeySpec(str.toCharArray(),salt,60_000,256);
            try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
            catch(Exception e){throw new IllegalStateException("Password hashing unavailable",e);}
            finally{spec.clearPassword();}
        }
    }
    private static final class Session {
        final UUID id; String name; UUID room; boolean connected=true; long offlineAt;
        Status status=Status.GUEST; boolean premium; long ineligibleAt;
        final LinkedHashSet<UUID> seen=new LinkedHashSet<>(),friends=new LinkedHashSet<>();
        final ArrayDeque<Long> adds=new ArrayDeque<>(),joins=new ArrayDeque<>(),creates=new ArrayDeque<>(),commands=new ArrayDeque<>();
        final LinkedHashMap<UUID,Invite> invites=new LinkedHashMap<>();
        Session(UUID id,String name){this.id=id;this.name=name;}
    }
    private static final class ActiveRoom {
        final UUID id=UUID.randomUUID();
        UUID host; final Source source; String name; int capacity; Permission permission; Pin pin;
        long revision,sequence,position,reference;
        boolean playing; Entry current;
        final LinkedHashSet<UUID> members=new LinkedHashSet<>();
        final ArrayList<Entry> queue=new ArrayList<>(),requests=new ArrayList<>(),history=new ArrayList<>(),suggestions=new ArrayList<>();
        final Map<UUID,Long> kicked=new HashMap<>(),suggestedAt=new HashMap<>();
        ActiveRoom(UUID host,Source source){this.host=host;this.source=source;members.add(host);}
        long position(long now){
            if(current==null)return 0;
            return Math.max(0,Math.min(current.track().durationMs(),position+(playing?Math.max(0,now-reference):0)));
        }
    }
    public RoomManager(LongSupplier clock){this(clock,new RoomBans());}
    public RoomManager(LongSupplier clock,RoomBans bans){this.clock=clock;this.bans=bans;}
    public synchronized long revision(){return revision;}
    public synchronized Set<UUID> takeDirty(){var result=Set.copyOf(dirty);dirty.clear();return result;}
    public synchronized void connect(UUID id,String name){
        Session s=sessions.computeIfAbsent(id,k->new Session(id,clean(name,32)));
        if(!s.connected&&clock.getAsLong()-s.offlineAt>=GRACE_MS)leave(s,false);
        if(!s.connected)s.ineligibleAt=clock.getAsLong();
        s.name=clean(name,32);if(savedFriends.containsKey(id))s.friends.addAll(savedFriends.get(id));s.connected=true;s.status=eligible(room(s),s)?Status.CONNECTED:Status.GUEST;s.offlineAt=0;dirty.add(id);changed(room(s));
    }
    public synchronized void disconnect(UUID id){
        Session s=sessions.get(id);if(s==null||!s.connected)return;
        s.connected=false;s.offlineAt=clock.getAsLong();s.premium=false;s.ineligibleAt=s.offlineAt;s.status=Status.RECONNECTING;changed(room(s));
    }
    public synchronized void tick(){
        long now=clock.getAsLong();
        for(Session s:List.copyOf(sessions.values()))if(!s.connected&&now-s.offlineAt>=GRACE_MS){
            leave(s,false);
            if(now-s.offlineAt>=300_000){sessions.remove(s.id);notices.remove(s.id);dirty.remove(s.id);}
        }
        for(ActiveRoom r:List.copyOf(rooms.values())){
            r.kicked.entrySet().removeIf(e->now>=e.getValue());
            for(Entry e:List.copyOf(r.suggestions))if(now-r.suggestedAt.getOrDefault(e.id(),now)>=SUGGEST_MS){
                removeSuggestion(r,e);notice(e.addedBy(),"Não foi possível consultar a faixa a tempo.");changed(r);
            }
            Session owner=sessions.get(r.host);
            if(owner.connected&&r.source==Source.SPOTIFY&&!owner.premium&&now-owner.ineligibleAt>=GRACE_MS){transferOldest(r);if(!rooms.containsKey(r.id))continue;}
            if(r.playing&&r.current!=null&&r.position(now)>=r.current.track().durationMs())advance(r,now,true);
            if(!sessions.get(r.host).connected){
                Session h=sessions.get(r.host);
                if(now-h.offlineAt>=GRACE_MS)transferOldest(r);
            }
        }
    }
    public synchronized String execute(UUID actor,Command c){
        Session s=sessions.get(actor);
        if(s==null||!s.connected)return "Sessão indisponível.";
        long now=clock.getAsLong();
        try{
            require(c!=null&&c.version()==VERSION&&c.requestId()!=null&&c.action()!=null,"Versão ou comando incompatível.");
            if(s.seen.contains(c.requestId()))return "";
            rate(s.commands,now,100,10_000);
            s.seen.add(c.requestId());if(s.seen.size()>512)s.seen.remove(s.seen.iterator().next());
            ActiveRoom r=room(s);
            switch(c.action()){
                case LIST -> {}
                case CAPABILITY -> {
                    if(s.premium!=c.flag()){
                        s.premium=c.flag();s.ineligibleAt=now;
                        s.status=eligible(r,s)?Status.CONNECTED:Status.GUEST;dirty.add(actor);changed(r);
                    }
                }
                case CREATE -> {
                    Source source=c.source()==null?Source.SPOTIFY:c.source();
                    require(source==Source.AUDIUS||s.premium,"Somente uma conta Spotify Premium pode hospedar esta sala.");
                    require(s.room==null,"Saia da sala atual primeiro.");
                    rate(s.creates,now,3,60_000);require(rooms.size()<MAX_ROOMS,"Limite de salas atingido.");
                    ActiveRoom newRoom=new ActiveRoom(actor,source);configure(newRoom,c);
                    // Creation and import are one atomic operation. No empty snapshot can pause the host.
                    if(c.track()!=null){
                        require(source==Source.SPOTIFY,"Salas Audius começam com sua própria fila.");
                        Track t=validate(c.track(),source);
                        newRoom.current=new Entry(UUID.randomUUID(),actor,s.name,t);
                        newRoom.position=Math.max(0,Math.min(t.durationMs(),c.value()));
                        newRoom.reference=now;newRoom.playing=c.flag();newRoom.sequence=1;
                    }
                    rooms.put(newRoom.id,newRoom);s.room=newRoom.id;s.status=Status.CONNECTED;changed(newRoom);
                    notice(s,"Sala criada.");
                }
                case JOIN -> {
                    ActiveRoom dest=rooms.get(c.target());require(dest!=null,"Sala inexistente.");
                    if(dest==r)break;
                    require(r==null||c.flag(),"Confirme a troca de sala.");
                    require(!bans.contains(dest.host,actor),"Você foi banido pelo Host.");
                    require(dest.kicked.getOrDefault(actor,Long.MIN_VALUE)<=now,"Aguarde 10 segundos após a expulsão.");
                    require(dest.members.size()<dest.capacity,"Sala lotada.");
                    if(dest.pin!=null){rate(s.joins,now,5,60_000);require(dest.pin.matches(c.pin()),"Senha incorreta.");}
                    leave(s,true);dest.members.add(actor);s.room=dest.id;s.status=eligible(dest,s)?Status.SYNCHRONIZING:Status.GUEST;
                    announce(dest,s.name+" entrou na sala.");s.invites.remove(dest.id);changed(dest);
                }
                case FRIEND,UNFRIEND -> {
                    require(c.target()!=null&&!actor.equals(c.target())&&sessions.containsKey(c.target()),"Jogador indisponível.");
                    if(c.action()==Action.FRIEND){require(s.friends.size()<128,"Limite de amigos.");s.friends.add(c.target());}
                    else s.friends.remove(c.target());
                    if(!savedFriends.containsKey(actor)&&savedFriends.size()>=4096)savedFriends.remove(savedFriends.keySet().iterator().next());
                    savedFriends.put(actor,new LinkedHashSet<>(s.friends));dirty.add(actor);changed(null);
                }
                default -> {
                    require(r!=null,"Você não está em uma sala.");
                    boolean owner=r.host.equals(actor),host=owner&&eligible(r,s);
                    switch(c.action()){
                        case LEAVE -> {require(c.target()==null||r.id.equals(c.target()),"Sala alterada.");leave(s,true);notice(s,"Você saiu da sala.");}
                        case CLOSE -> {host(owner);require(c.flag(),"Confirme o encerramento.");close(r,"Sala encerrada.");}
                        case SETTINGS -> {host(host);configure(r,c);if(r.permission==Permission.DENY){
                            for(Entry e:r.requests)notice(e.addedBy(),"Solicitação cancelada pela nova permissão.");r.requests.clear();
                            for(Entry e:List.copyOf(r.suggestions)){notice(e.addedBy(),"Sugestão cancelada pela nova permissão.");removeSuggestion(r,e);}
                        }changed(r);}
                        case ADD -> {
                            require(host||r.permission!=Permission.DENY,"O Host não permite adicionar músicas.");
                            rate(s.adds,now,5,10_000);
                            require(eligible(r,s),"Convidados devem sugerir um link para o Host.");
                            Track t=validate(c.track(),r.source);Entry e=new Entry(UUID.randomUUID(),actor,s.name,t);
                            accept(r,e,host,now);
                        }
                        case SUGGEST -> {
                            require(r.source==Source.SPOTIFY,"Pesquise no catálogo Audius.");
                            require(host||r.permission!=Permission.DENY,"O Host não permite adicionar músicas.");
                            rate(s.adds,now,5,10_000);
                            String uri=c.track()==null?null:c.track().uri();
                            require(uri!=null&&uri.matches("spotify:track:[0-9A-Za-z]{22}"),"Faixa inválida.");
                            require(r.suggestions.size()<MAX_REQUESTS&&r.suggestions.stream().filter(e->e.addedBy().equals(actor)).count()<5,"Limite de sugestões.");
                            Entry e=new Entry(UUID.randomUUID(),actor,s.name,new Track(uri,"","","",0));
                            r.suggestions.add(e);r.suggestedAt.put(e.id(),now);notice(s,"Consultando faixa pelo Host…");changed(r);
                        }
                        case RESOLVE -> {
                            host(host);require(r.source==Source.SPOTIFY,"Catálogo incompatível.");Entry e=find(r.suggestions,c.target());
                            if(!c.flag()){removeSuggestion(r,e);notice(e.addedBy(),"Faixa indisponível.");changed(r);break;}
                            Track t=validate(c.track(),r.source);require(t.uri().equals(e.track().uri()),"Faixa diferente da sugestão.");
                            removeSuggestion(r,e);changed(r);
                            if(!r.members.contains(e.addedBy())||(!e.addedBy().equals(r.host)&&r.permission==Permission.DENY)){
                                notice(e.addedBy(),"Sugestão cancelada.");break;
                            }
                            try{accept(r,new Entry(e.id(),e.addedBy(),e.addedByName(),t),e.addedBy().equals(r.host),now);}
                            catch(IllegalArgumentException failure){notice(e.addedBy(),failure.getMessage());}
                        }
                        case APPROVE,REJECT -> {
                            host(host);Entry e=find(r.requests,c.target());
                            if(c.action()==Action.APPROVE){require(r.queue.size()<MAX_QUEUE,"Fila cheia.");enqueue(r,e,now);notice(e.addedBy(),"Música aprovada: "+e.track().title());}
                            else notice(e.addedBy(),"O Host recusou: "+e.track().title());
                            r.requests.remove(e);changed(r);
                        }
                        case REMOVE -> {
                            Entry e=find(r.queue,c.target());require(host||e.addedBy().equals(actor),"Sem permissão.");
                            r.queue.remove(e);changed(r);
                        }
                        case MOVE -> {host(host);Entry e=find(r.queue,c.target());int i=r.queue.indexOf(e);
                            int target=(int)Math.max(0,Math.min(r.queue.size()-1,c.value()));r.queue.remove(i);r.queue.add(target,e);changed(r);}
                        case CLEAR -> {host(host);r.queue.clear();changed(r);}
                        case PAUSE,RESUME,SEEK -> {
                            host(host);require(r.current!=null,"Nenhuma música em reprodução.");
                            r.position=c.action()==Action.SEEK?Math.max(0,Math.min(r.current.track().durationMs(),c.value())):r.position(now);
                            r.reference=now;if(c.action()!=Action.SEEK)r.playing=c.action()==Action.RESUME;r.sequence++;changed(r);
                        }
                        case NEXT -> {host(host);advance(r,now,true);}
                        case PREVIOUS -> {host(host);if(c.flag()&&!r.history.isEmpty()){
                            if(r.current!=null&&r.queue.size()<MAX_QUEUE)r.queue.add(0,r.current);
                            r.current=r.history.removeLast();r.playing=true;
                        }r.position=0;r.reference=now;r.sequence++;changed(r);}
                        case KICK,BAN -> {
                            host(host);Session member=member(r,c.target());require(!member.id.equals(actor),"Não remova o Host.");
                            if(c.action()==Action.BAN){require(bans.add(actor,member.id),"Não foi possível salvar o banimento.");}
                            else{require(r.kicked.containsKey(member.id)||r.kicked.size()<1024,"Muitas expulsões; aguarde.");r.kicked.put(member.id,now+KICK_MS);}
                            leave(member,true);notice(member,c.action()==Action.BAN?"Você foi banido pelo Host.":"Você foi expulso. Aguarde 10 segundos.");
                        }
                        case TRANSFER -> {host(host);Session member=member(r,c.target());require(member.connected&&eligible(r,member),"O novo Host precisa estar conectado e ter acesso ao catálogo da sala.");promote(r,member.id);}
                        case STATUS -> {require(c.status()!=null&&c.status()!=Status.RECONNECTING,"Estado inválido.");Status status=eligible(r,s)?c.status():c.status()==Status.LOCAL?Status.LOCAL:Status.GUEST;if(s.status!=status){s.status=status;changed(r);}}
                        case INVITE -> {Session target=sessions.get(c.target());require(target!=null&&target.connected&&!r.members.contains(target.id),"Jogador indisponível.");
                            require(!bans.contains(r.host,target.id),"Jogador banido pelo Host.");
                            require(target.invites.size()<16||target.invites.containsKey(r.id),"Muitos convites pendentes.");
                            target.invites.put(r.id,new Invite(r.id,r.name,s.name));notice(target,s.name+" convidou você para "+r.name);changed(null);}
                        default -> throw new IllegalArgumentException("Comando inválido.");
                    }
                }
            }
            return "";
        }catch(IllegalArgumentException e){return e.getMessage();}
    }
    private static void configure(ActiveRoom r,Command c){
        String name=clean(c.name(),40);require(name.codePointCount(0,name.length())>=3,"Nome: 3 a 40 caracteres.");
        require(c.capacity()>=2&&c.capacity()<=32&&c.capacity()>=r.members.size(),"Capacidade inválida (2–32; respeite a ocupação).");
        require(c.permission()!=null,"Permissão inválida.");
        Pin pin=c.pin()==null?r.pin:Pin.create(c.pin());r.name=name;r.capacity=c.capacity();r.permission=c.permission();r.pin=pin;
    }
    private void removeSuggestion(ActiveRoom r,Entry e){r.suggestions.remove(e);r.suggestedAt.remove(e.id());}
    private void accept(ActiveRoom r,Entry e,boolean host,long now){
        if(!host&&r.permission==Permission.APPROVAL_REQUIRED){
            require(r.requests.size()<MAX_REQUESTS&&r.requests.stream().filter(q->q.addedBy().equals(e.addedBy())).count()<5,"Limite de solicitações.");
            r.requests.add(e);notice(e.addedBy(),"Aguarde o Host aprovar a música.");notice(r.host,e.addedByName()+" solicitou "+e.track().title());changed(r);
        }else{enqueue(r,e,now);notice(e.addedBy(),"Música adicionada à fila: "+e.track().title());}
    }
    private void enqueue(ActiveRoom r,Entry e,long now){
        require(r.queue.size()<MAX_QUEUE,"Fila cheia.");r.queue.add(e);
        if(r.current==null)advance(r,now,false);else changed(r);
    }
    private void advance(ActiveRoom r,long now,boolean remember){
        if(remember&&r.current!=null){r.history.add(r.current);if(r.history.size()>100)r.history.removeFirst();}
        r.current=r.queue.isEmpty()?null:r.queue.removeFirst();r.playing=r.current!=null;r.position=0;r.reference=now;r.sequence++;changed(r);
    }
    private void leave(Session s,boolean voluntary){
        ActiveRoom r=room(s);if(r==null)return;s.room=null;s.status=s.premium?Status.CONNECTED:Status.GUEST;r.members.remove(s.id);dirty.add(s.id);
        r.requests.removeIf(e->e.addedBy().equals(s.id));
        for(Entry e:List.copyOf(r.suggestions))if(e.addedBy().equals(s.id))removeSuggestion(r,e);
        if(r.members.isEmpty())close(r,"Sala encerrada.");
        else {if(r.host.equals(s.id))transferOldest(r);if(rooms.containsKey(r.id)){if(voluntary)announce(r,s.name+" saiu da sala.");changed(r);}}
    }
    private void transferOldest(ActiveRoom r){
        UUID next=r.members.stream().filter(id->!id.equals(r.host)&&sessions.get(id).connected&&eligible(r,sessions.get(id))).findFirst().orElse(null);
        if(next==null){close(r,"Sala encerrada.");return;}
        promote(r,next);
    }
    private void promote(ActiveRoom r,UUID next){
        r.host=next;notice(next,"Você agora é o Host.");
        for(UUID id:List.copyOf(r.members))if(!id.equals(next)&&bans.contains(next,id)){
            leave(sessions.get(id),true);notice(id,"Você foi banido pelo novo Host.");
        }
        changed(r);
    }
    private void close(ActiveRoom r,String msg){
        for(UUID id:r.members){Session s=sessions.get(id);if(s!=null){s.room=null;s.status=s.premium?Status.CONNECTED:Status.GUEST;notice(s,msg);}}
        rooms.remove(r.id);for(Session s:sessions.values())s.invites.remove(r.id);changed(null);
    }
    private ActiveRoom room(Session s){return s.room==null?null:rooms.get(s.room);}
    private Session member(ActiveRoom r,UUID id){require(id!=null&&r.members.contains(id),"Participante inexistente.");return sessions.get(id);}
    private static Entry find(List<Entry> entries,UUID id){return entries.stream().filter(e->e.id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Item inexistente."));}
    private static void host(boolean host){require(host,"Somente o Host pode fazer isso.");}
    private static void require(boolean ok,String error){if(!ok)throw new IllegalArgumentException(error);}
    private static void rate(ArrayDeque<Long> queue,long now,int limit,long time){
        while(!queue.isEmpty()&&now-queue.peekFirst()>=time)queue.removeFirst();
        require(queue.size()<limit,"Muitas tentativas. Aguarde.");queue.addLast(now);
    }
    private static String clean(String value,int max){
        if(value==null)return "";
        return value.codePoints().filter(c->!Character.isISOControl(c)&&c!=167&&Character.getType(c)!=Character.FORMAT)
            .limit(max).collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString().strip();
    }
    private static boolean eligible(ActiveRoom r,Session s){return (r!=null&&r.source==Source.AUDIUS)||s.premium;}
    private static Track validate(Track t,Source source){
        require(t!=null&&uriMatches(source,t.uri()),"Faixa inválida.");
        require(t.durationMs()>=1000&&t.durationMs()<=(source==Source.AUDIUS?3_600_000:86_400_000),"Duração indisponível.");
        String art=source==Source.SPOTIFY&&t.art()!=null&&t.art().matches("https://i\\.scdn\\.co/image/[0-9a-fA-F]{40,64}")?t.art():"";
        String title=clean(t.title(),120);return new Track(t.uri(),title.isBlank()?t.uri():title,clean(t.artist(),120),art,t.durationMs());
    }
    private Member memberView(Session s){return new Member(s.id,s.name,s.status,s.premium);}
    private void changed(ActiveRoom r){revision++;if(r!=null){r.revision++;dirty.addAll(r.members);}}
    private void notice(Session s,String msg){notice(s.id,msg);}
    private void notice(UUID id,String msg){notices.put(id,msg);dirty.add(id);}
    private void announce(ActiveRoom r,String msg){for(UUID id:r.members)notice(id,msg);}
    public synchronized Snapshot snapshot(UUID id,String error,long echo){return snapshot(id,error,echo,null);}
    public synchronized Snapshot snapshot(UUID id,String error,long echo,UUID responseId){
        Session s=sessions.get(id);if(s==null)return new Snapshot(revision,null,List.of(),List.of(),List.of(),List.of(),"Sessão indisponível.",echo,responseId,"Sessão indisponível.");
        ActiveRoom r=room(s);long now=clock.getAsLong();
        Room view=r==null?null:new Room(r.id,r.name,r.host,r.capacity,r.permission,r.pin!=null,r.revision,r.sequence,r.current,r.playing,r.position(now),
            r.members.stream().map(sessions::get).map(this::memberView).toList(),List.copyOf(r.queue),r.host.equals(id)?List.copyOf(r.requests):r.requests.stream().filter(e->e.addedBy().equals(id)).toList(),r.host.equals(id)?List.copyOf(r.suggestions):List.of(),r.source);
        List<Directory> directory=rooms.values().stream().map(q->new Directory(q.id,q.name,q.host,sessions.get(q.host).name,q.members.size(),q.capacity,q.pin!=null,
            q.current==null?"":q.current.track().title(),q.members.stream().anyMatch(s.friends::contains),q.source))
            .sorted(Comparator.comparing((Directory d)->d.count()>=d.capacity()).thenComparing(Directory::name,String.CASE_INSENSITIVE_ORDER)).toList();
        String notice=notices.remove(id);
        return new Snapshot(revision,view,directory,sessions.values().stream().filter(p->p.connected&&!p.id.equals(id)).limit(128).map(this::memberView).toList(),
            List.copyOf(s.friends),List.copyOf(s.invites.values()),notice==null?"":notice,echo,responseId,error==null?"":error);
    }
}
