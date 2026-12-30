package com.saymuc.spotifymod.ui.screens.player;

import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.*;
import com.saymuc.spotifymod.ui.theme.Theme;
import static com.saymuc.spotifymod.ui.screens.player.PlayerView.*;
import java.util.*;
import java.util.function.Consumer;

/** Retained player and browser. The UI owns navigation only; actions delegate to the domain. */
public final class PlayerScreen extends UiNode {
    private enum Page { SEARCH, LIBRARY, PLAYLIST }
    private final Actions actions;
    private State state;
    private Page page=Page.SEARCH, origin=Page.SEARCH;
    private String query="",filter="",status="",searchStatus="";
    private long request,playRequest,searchOffset,libraryOffset,restoredOffset;
    private boolean starting,loading,showLyrics,live=true,restore;
    private boolean builtAvailable,builtPremium,builtParty;
    private Item open;
    private List<Item> items=Collections.emptyList(),shown=Collections.emptyList(),savedSearch=Collections.emptyList();
    private UiNode header,body;
    private Label title,artist,health,time,volume,feedback;
    private ImageTile cover;
    private Button previous,pause,next,shuffle,playlistPlay,playlistShuffle,library,lyricsTab;
    private SeekBar progress;
    private VirtualList list;
    private LyricsPanel lyricPanel;
    private TextField input;
    public PlayerScreen(Actions actions,State state){this.actions=Objects.requireNonNull(actions);this.state=Objects.requireNonNull(state);build();}
    public String pageName(){return page.name();}
    public List<Item> shownItems(){return shown;}
    public boolean loading(){return loading;}
    private static Flex row(UiNode... ns){Flex f=new Flex(true,0,4);for(UiNode n:ns)f.add(n);return f;}
    private static Flex col(UiNode... ns){Flex f=new Flex(false,0,3);for(UiNode n:ns)f.add(n);return f;}
    private Button button(String s,Runnable r){return new Button(s,Button.Kind.SECONDARY,r);}
    private Button primary(String s,Runnable r){return new Button(s,Button.Kind.PRIMARY,r);}
    private Label label(String s){return new Label(s,Label.Role.BODY).fit();}
    private Label muted(String s){return new Label(s,Label.Role.MUTED).fit();}
    private void build(){
        if(header!=null)remove(header);if(body!=null)remove(body);
        input=null;list=null;title=artist=health=time=volume=feedback=null;cover=null;progress=null;lyricPanel=null;
        previous=pause=next=shuffle=playlistPlay=playlistShuffle=library=lyricsTab=null;
        builtAvailable=state.available;builtPremium=state.premium;builtParty=state.party;
        header=row(new Label("Spotify",Label.Role.HEADING),button("Salas de música",actions::rooms),button("Configurações",actions::settings),button("Fechar",actions::close));
        add(header);
        if(!state.available){
            ScrollColumn form=new ScrollColumn();form.append(label("Conecte Spotify Premium ou entre em uma sala."),24);
            form.append(primary("Conectar ao Spotify",actions::login),28);body=form;add(body);return;
        }
        title=new Label("",Label.Role.HEADING).fit();artist=label("");health=muted("");time=muted("");volume=muted("");
        cover=new ImageTile("");
        progress=new SeekBar(v->actions.control(Control.SEEK,Math.round(v*state.duration)));
        previous=button("Anterior",()->actions.control(Control.PREVIOUS,0));
        pause=primary("Tocar",()->actions.control(Control.PLAY_PAUSE,0));
        next=button("Próxima",()->actions.control(Control.NEXT,0));
        shuffle=button("Shuffle",()->actions.control(Control.SHUFFLE,0));
        UiNode transport=row(previous,pause,next,shuffle);
        UiNode volumeRow=row(button("-",()->actions.control(Control.VOLUME_DOWN,0)),volume,button("+",()->actions.control(Control.VOLUME_UP,0)));
        UiNode top=new UiNode(){
            {add(cover);add(title);add(artist);add(health);}
            @Override protected void layoutChildren(){
                Rect r=bounds();int art=Math.min(92,Math.min(r.height,r.width/3));
                cover.layout(new Rect(r.x,r.y,art,art));
                int x=r.x+art+4,w=Math.max(0,r.right()-x);
                int hTitle=Math.min(23,r.height),hArtist=Math.min(17,Math.max(0,r.height-hTitle));
                title.layout(new Rect(x,r.y,w,hTitle));
                artist.layout(new Rect(x,r.y+hTitle,w,hArtist));
                health.layout(new Rect(x,r.y+hTitle+hArtist,w,Math.min(18,Math.max(0,r.height-hTitle-hArtist))));
            }
            @Override protected void draw(UiRenderBackend b,Theme t){}
        };
        UiNode timeline=row(progress,time);
        UiNode now=new UiNode(){
            {add(top);add(timeline);add(transport);add(volumeRow);}
            @Override protected void layoutChildren(){
                Rect r=bounds();int topH=Math.max(0,r.height-56);
                top.layout(new Rect(r.x,r.y,r.width,topH));
                timeline.layout(new Rect(r.x,r.y+topH,r.width,14));
                transport.layout(new Rect(r.x,r.y+topH+15,r.width,21));
                volumeRow.layout(new Rect(r.x,r.y+topH+37,r.width,18));
            }
            @Override protected void draw(UiRenderBackend b,Theme t){}
        };
        library=button(page==Page.SEARCH?"Playlist":"Voltar",this::navigate);
        lyricsTab=button(showLyrics?"Resultados":"Letras",()->{saveListOffset();showLyrics=!showLyrics;build();});
        UiNode tabs=row(library,lyricsTab);
        UiNode tools;
        if(page==Page.PLAYLIST){
            playlistPlay=button("Tocar playlist",()->startPlaylist(false));
            playlistShuffle=button("Shuffle",()->startPlaylist(true));
            tools=row(label(open==null?"":open.title),playlistPlay,playlistShuffle);
        } else {
            boolean search=page==Page.SEARCH;
            input=new TextField(search?200:100,false,c->true,v->{if(search)query=v;else{filter=v;restoredOffset=0;applyFilter();}});
            input.setValue(search?query:filter);input.setPlaceholder(search?(state.premium?"Buscar músicas e playlists":"Link de uma faixa Spotify"):"Filtrar playlists");input.setWeight(3);
            if(search){input.onSubmit(this::search);tools=row(input,primary(state.premium?"Buscar":"Enviar",this::search));}
            else tools=row(label("Filtrar playlists"),input);
        }
        feedback=muted(status);
        list=new VirtualList(38,shown.size(),i->resultRow(shown.get(i)));
        list.scrollTo(restoredOffset);
        lyricPanel=new LyricsPanel();
        body=new UiNode(){
            {add(now);add(tabs);add(tools);add(feedback);add(list);add(lyricPanel);}
            @Override protected void layoutChildren(){
                Rect r=bounds();boolean wide=r.width>=480;
                int side=wide?Math.min(280,r.width/2):0;
                int nh=wide?Math.min(154,r.height):Math.min(114,Math.max(0,r.height*55/100));
                Rect player=new Rect(r.x,r.y,wide?side-4:r.width,nh);
                now.layout(player);
                Rect content=wide?new Rect(r.x+side,r.y,r.width-side,r.height):new Rect(r.x,r.y+nh+3,r.width,Math.max(0,r.height-nh-3));
                int bar=Math.min(23,content.height/5),hint=Math.min(15,content.height/7);
                tabs.layout(new Rect(content.x,content.y,content.width,bar));
                tools.setVisible(!showLyrics);feedback.setVisible(!showLyrics);list.setVisible(!showLyrics);lyricPanel.setVisible(showLyrics);
                if(showLyrics){lyricPanel.layout(new Rect(content.x,content.y+bar,content.width,Math.max(0,content.height-bar)));return;}
                tools.layout(new Rect(content.x,content.y+bar+2,content.width,bar));
                feedback.layout(new Rect(content.x,content.y+2*bar+3,content.width,hint));
                int y=content.y+2*bar+hint+4;
                list.layout(new Rect(content.x,y,content.width,Math.max(0,content.bottom()-y)));
            }
            @Override protected void draw(UiRenderBackend b,Theme t){}
        };
        add(body);sync();
    }
    @Override protected void layoutChildren(){
        Rect r=bounds().inset(6);int h=Math.min(30,r.height);
        header.layout(new Rect(r.x,r.y,r.width,h));
        if(body!=null)body.layout(new Rect(r.x,r.y+h+4,r.width,Math.max(0,r.height-h-4)));
    }
    @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
    private UiNode resultRow(Item item){
        ImageTile art=new ImageTile(item.cover);
        Flex text=col(label(item.title),muted(item.subtitle));text.setWeight(4);
        Button select=button(item.playlist||page==Page.LIBRARY?"Abrir":state.party?"+":"Tocar",()->pick(item));
        Surface p=new Surface(Surface.Kind.PANEL,3);p.add(row(art,text,select));return p;
    }
    private void saveListOffset(){if(list!=null&&!showLyrics)restoredOffset=list.offset();}
    private void navigate(){
        if(!state.premium)return;
        saveListOffset();showLyrics=false;
        if(page==Page.PLAYLIST){
            page=origin;open=null;starting=false;playRequest++;request++;
            if(page==Page.SEARCH){items=savedSearch;shown=items;status=searchStatus;restoredOffset=searchOffset;loading=false;build();}
            else{restoredOffset=libraryOffset;load(actions::library);}
        }else if(page==Page.LIBRARY){
            libraryOffset=restoredOffset;page=Page.SEARCH;request++;items=savedSearch;shown=items;status=searchStatus;restoredOffset=searchOffset;loading=false;build();
        }else{
            savedSearch=items;searchStatus=status;searchOffset=restoredOffset;
            page=Page.LIBRARY;restoredOffset=libraryOffset;load(actions::library);
        }
    }
    private void search(){
        if(!state.available||query.trim().isEmpty())return;
        if(!state.premium){
            if(state.party&&actions.suggest(query.trim())){query="";input.setValue("");status="Sugestão enviada ao Host.";}
            else status="Entre numa sala ou conecte Spotify Premium.";
            sync();return;
        }
        restoredOffset=0;showLyrics=false;String value=query.trim();load(cb->actions.search(value,cb));
    }
    private void load(Consumer<Consumer<Result>> loader){
        long token=++request;playRequest++;starting=false;loading=true;status="Carregando…";items=shown=Collections.emptyList();build();
        loader.accept(result->{
            if(!live||token!=request)return;
            loading=false;items=result.items;
            status=result.status==Status.FAILED?"Falha ao carregar. Tente novamente.":result.status==Status.PARTIAL?"Resultados parciais.":items.isEmpty()?"Nenhum resultado.":"";
            applyFilter();if(list!=null)list.scrollTo(restoredOffset);
        });
    }
    private void applyFilter(){
        List<Item> result=items;
        if(page==Page.LIBRARY&&!filter.trim().isEmpty()){
            result=new ArrayList<>();String q=filter.trim().toLowerCase(Locale.ROOT);
            for(Item i:items)if(i.title.toLowerCase(Locale.ROOT).contains(q))result.add(i);
        }
        shown=result;if(list!=null)list.refresh(shown.size());sync();
    }
    private void pick(Item item){
        if(!state.premium||!state.available)return;
        if(item.playlist||page==Page.LIBRARY){
            saveListOffset();origin=page;
            if(page==Page.SEARCH){savedSearch=items;searchStatus=status;searchOffset=restoredOffset;}else libraryOffset=restoredOffset;
            page=Page.PLAYLIST;open=item;restoredOffset=0;load(cb->actions.playlist(item.id,cb));return;
        }
        long token=++playRequest;starting=false;actions.pick(item,ok->{if(live&&token==playRequest){status=ok?"Solicitação enviada.":"Falha ao iniciar reprodução.";sync();}});
    }
    private void startPlaylist(boolean random){
        if(open==null||starting||state.party||!state.premium)return;
        starting=true;long token=++playRequest;sync();actions.playPlaylist(open.id,random,ok->{
            if(!live||token!=playRequest)return;starting=false;status=ok?"Playlist enviada.":"Falha ao iniciar playlist.";sync();
        });
    }
    public void update(State nextState){
        state=Objects.requireNonNull(nextState);
        if(builtAvailable!=state.available||builtPremium!=state.premium||builtParty!=state.party){resetNavigation();build();}
        else sync();
    }
    private void resetNavigation(){
        request++;playRequest++;page=Page.SEARCH;open=null;query=filter=status=searchStatus="";
        items=shown=savedSearch=Collections.emptyList();searchOffset=libraryOffset=restoredOffset=0;starting=loading=showLyrics=restore=false;
    }
    /** Preserve search state while open, but let the existing service own playlist metadata caching. */
    public void suspend(){
        live=false;request++;playRequest++;if(loading&&page==Page.SEARCH)status="Busca interrompida. Tente novamente.";loading=starting=false;saveListOffset();
        if(page!=Page.SEARCH){items=shown=Collections.emptyList();restore=true;if(list!=null)list.refresh(0);}
    }
    public void resume(){
        live=true;if(restore){restore=false;if(page==Page.LIBRARY)load(actions::library);else if(open!=null)load(cb->actions.playlist(open.id,cb));}
    }
    public void reset(){live=false;resetNavigation();build();}
    private void sync(){
        if(title==null)return;
        title.setText(state.title.isEmpty()?"Nada tocando":state.title);artist.setText(state.artist);
        health.setText(state.room.isEmpty()?state.health:state.room+" · "+state.health);cover.setImage(state.cover);
        time.setText(format(state.position)+" / "+format(state.duration));volume.setText("Volume "+state.volume+"%");
        progress.setProgress(state.duration>0?state.position/(double)state.duration:0);
        boolean control=!state.party||state.host;
        previous.setEnabled(control);pause.setEnabled(control);next.setEnabled(control);progress.setEnabled(control&&state.duration>0);
        pause.setLabel(state.playing?"Pausar":"Tocar");shuffle.setEnabled(state.premium&&!state.party);shuffle.setSelected(state.shuffle);
        library.setEnabled(state.premium);lyricsTab.setSelected(showLyrics);
        if(playlistPlay!=null){playlistPlay.setEnabled(!starting&&!state.party&&state.premium);playlistShuffle.setEnabled(!starting&&!state.party&&state.premium);playlistShuffle.setSelected(state.shuffle&&open!=null&&open.id.equals(state.playlist));}
        feedback.setText(status.isEmpty()&&page==Page.LIBRARY&&shown.isEmpty()&&!loading?"Nenhuma playlist encontrada.":status);
    }
    public List<String> visibleCovers(){
        List<String> keys=new ArrayList<>();if(!state.cover.isEmpty())keys.add(state.cover);
        if(list!=null&&list.visible()&&!showLyrics){
            int first=(int)Math.max(0,list.offset()/38),last=Math.min(shown.size(),first+list.bounds().height/38+2);
            for(int i=first;i<last;i++)if(!shown.get(i).cover.isEmpty())keys.add(shown.get(i).cover);
        }
        return keys;
    }
    private static String format(long ms){long sec=Math.max(0,ms/1000);return sec/60+":"+(sec%60<10?"0":"")+sec%60;}
    private final class LyricsPanel extends UiNode {
        private List<String> source;
        private final Map<Integer,List<String>> wrapped=new HashMap<>();
        private int width=-1;private Theme theme;private TextStyle active;
        private List<String> lines(int i,UiRenderBackend b,TextStyle style,int maxWidth){
            List<String> result=wrapped.get(i);
            if(result==null){
                result=com.saymuc.spotifymod.ui.typography.TextFlow.wrap(state.lyrics.get(i),maxWidth,3,s->b.textWidth(s,style));
                wrapped.put(i,result);
            }
            return result;
        }
        @Override protected void draw(UiRenderBackend b,Theme t){
            Rect r=bounds().inset(4);
            if(!state.lyricsEnabled||state.lyrics.isEmpty()){b.text(!state.lyricsEnabled?"Letras desativadas":state.lyricStatus,r.x,r.y,t.muted);return;}
            if(source!=state.lyrics||width!=r.width||theme!=t){source=state.lyrics;width=r.width;theme=t;active=new TextStyle(12,t.accent,true);wrapped.clear();}
            double cursor=state.lyricCursor;int current=Math.max(0,(int)Math.floor(cursor));
            current=Math.min(current,state.lyrics.size()-1);
            int step=Math.max(16,b.lineHeight(t.body)+6);
            int first=Math.max(0,current-2),last=Math.min(state.lyrics.size(),current+3);
            wrapped.keySet().removeIf(i->i<first||i>=last);
            int center=r.y+r.height/2-(int)Math.round((cursor-Math.floor(cursor))*step);
            // Wrap with bold metrics so highlighted and neighbouring lines use consistent geometry.
            int y=center-lines(current,b,active,r.width).size()*step/2;
            for(int i=current-1;i>=first;i--)y-=lines(i,b,active,r.width).size()*step;
            for(int i=first;i<last;i++){
                TextStyle style=i==(int)Math.floor(cursor)?active:t.muted;
                for(String line:lines(i,b,active,r.width)){
                    b.text(line,r.x+Math.max(0,(r.width-b.textWidth(line,style))/2),y,style);y+=step;
                }
            }
        }
    }
}
