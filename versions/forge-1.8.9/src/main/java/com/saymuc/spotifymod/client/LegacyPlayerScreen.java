package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import java.io.IOException;
import java.awt.Desktop;
import java.net.URI;
import java.util.List;

/** Search, library, playback and synchronized lyrics. Navigation is retained until world exit. */
final class LegacyPlayerScreen extends LegacyScreen {
    private static List<SearchItem> rows=List.of();
    private static String query="",playlist="",playlistTitle="";
    private static int offset;
    private static boolean library;
    private static long request;
    private GuiTextField search;
    private PlayerScreenLayout layout;
    private final PlayerScreenRenderer renderer=new PlayerScreenRenderer();
    private GuiButton previous,play,next,shuffle;
    private boolean connectedWidgets,premiumWidgets,partyWidgets;
    private final SpotifyService s=ForgeSpotifyMod.service();
    LegacyPlayerScreen(GuiScreen parent){super(parent);}
    static void resetWorld(){request++;rows=List.of();query=playlist=playlistTitle="";offset=0;library=false;}
    @Override void build(){
        layout=PlayerScreenLayout.of(width,height);search=null;
        previous=play=next=shuffle=null;
        connectedWidgets=s.playerMenusAllowed();premiumWidgets=s.hasPremium();partyWidgets=PartyClient.get().active();
        button("X",layout.closeX(),4,22,this::back);
        button("Configurações",layout.settingsX(),4,layout.settingsW(),()->mc.displayGuiScreen(new LegacySettingsScreen(this)));
        button("Salas de música",layout.roomsX(),4,layout.roomsW(),()->PartyClient.get().open(this));
        if(!connectedWidgets){
            button("Conectar ao Spotify",width/2-90,height/2-10,180,()->login(false));return;
        }
        int left=layout.listX(),w=layout.listW();
        if(!premiumWidgets){library=false;playlist="";rows=List.of();}
        if(!library){
            search=field(query,left,PlayerScreenLayout.SEARCH_Y,Math.max(1,w-66),200);
            button(premiumWidgets?"Buscar":"Enviar",left+w-62,PlayerScreenLayout.SEARCH_Y,62,this::loadSearch);
        }
        button(library?"Voltar":"Playlist",left,PlayerScreenLayout.TOOLBAR_Y,layout.tabW(),()->{
            if(library){if(!playlist.isEmpty()){playlist="";load(s::library);return;}library=false;playlist="";loadSearch();}
            else{library=true;playlist="";load(s::library);}
        }).enabled=premiumWidgets;
        if(!playlist.isEmpty()){
            button(">",layout.playlistPlayX(),PlayerScreenLayout.TOOLBAR_Y,24,()->s.playPlaylist(playlist,false,this::done)).enabled=!partyWidgets;
            button("Shuffle",layout.playlistShuffleX(),PlayerScreenLayout.TOOLBAR_Y,layout.playlistShuffleW(),()->s.playPlaylist(playlist,true,this::done)).enabled=!partyWidgets;
        }
        previous=transport("|<",0,s::previous);
        play=transport(">",1,s::togglePlayback);
        next=transport(">|",2,s::next);
        shuffle=transport("Shuffle",3,()->s.toggleShuffle(this::done));
        button("-",layout.playerX(),layout.volumeY(),layout.volumeButtonW(),()->s.adjustVolume(false));
        button("+",layout.playerX()+layout.playerW()-layout.volumeButtonW(),layout.volumeY(),layout.volumeButtonW(),()->s.adjustVolume(true));
        syncControls();
    }
    private GuiButton transport(String text,int i,Runnable run){
        return button(text,layout.transportX(i),layout.controlsY(),layout.transportW(i),run);
    }
    private void syncControls(){
        if(play==null)return;
        boolean host=!PartyClient.get().active()||PartyClient.get().host();
        previous.enabled=play.enabled=next.enabled=host;
        shuffle.enabled=s.hasPremium()&&!PartyClient.get().active();
        play.displayString=s.viewState().playing()?"||":">";
        shuffle.displayString=s.isShuffle()?"Shuffle ON":"Shuffle";
    }
    void login(boolean reconnect){
        var auth=(java.util.function.Consumer<String>)url->mc.displayGuiScreen(new LegacyLoginScreen(this,url));
        if(reconnect)s.reconnect(auth,this::loginDone);else s.login(auth,this::loginDone);
    }
    private void loginDone(Exception e){done(e);if(mc.currentScreen instanceof LegacyLoginScreen)mc.displayGuiScreen(this);if(mc.currentScreen==this)refresh();}
    private void done(Exception e){message=e==null?"Pronto.":"Falha na operação do Spotify.";}
    private void loadSearch(){
        if(search!=null)query=search.getText().trim();
        library=false;playlist="";
        if(!s.hasPremium()){
            if(!PartyClient.get().suggest(query))message="Entre numa sala para sugerir um link Spotify.";
            else message="Sugestão enviada.";return;
        }
        load(cb->s.search(query,cb));
    }
    private void load(java.util.function.Consumer<java.util.function.Consumer<LookupResult<SearchItem>>> f){
        long current=++request;offset=0;rows=List.of();message="Carregando...";refresh();
        f.accept(result->{if(request!=current)return;rows=result.items();message=result.status()==LookupResult.Status.SUCCESS?"":result.status()==LookupResult.Status.PARTIAL?"Resultados parciais.":"Falha ao carregar.";});
    }
    private int rowCount(){return layout.listRows();}
    @Override void drawContent(int mx,int my,float delta){
        if(!playlistTitle.isEmpty()&&!playlist.isEmpty())label(playlistTitle,layout.listX(),PlayerScreenLayout.SEARCH_Y+6,layout.listW(),0xFF65D6A4);
        if(!connectedWidgets){
            heading("Spotify Mod");drawCenteredString(fontRendererObj,"Conecte uma conta Premium ou participe de uma sala.",width/2,height/2+16,0xFFFFFFFF);return;
        }
        int right=layout.split(),w=layout.listW();
        var state=s.viewState();
        if(PartyClient.get().active())label("Sala: "+PartyClient.get().room().name(),8,10,Math.max(0,layout.roomsX()-12),0xFF65D6A4);
        for(int i=0;i<rowCount()&&offset+i<rows.size();i++){
            var item=rows.get(offset+i);int y=PlayerScreenLayout.LIST_Y+i*PlayerScreenLayout.ROW_H;
            drawRect(8,y,right-5,y+24,0xD923282C);
            if(item.imageUrl()!=null&&!item.imageUrl().isEmpty())ForgeCanvas.INSTANCE.cover(item.imageUrl(),10,y+2,20);
            boolean playing=state.uri().equals(item.uri());
            if(playing){for(int bar=0;bar<3;bar++){int h=(int)(12*PlayingIndicator.height(bar,System.nanoTime(),state.playing()));drawRect(10+bar*3,y+22-h,12+bar*3,y+22,PlayingIndicator.GREEN);}}
            label(item.title(),34,y+3,w-26,playing?0xFF65D6A4:0xFFFFFF);
            label(item.subtitle(),34,y+13,w-26,0xBFC8CC);
        }
        String health=PartyClient.get().localGuest()?PartyClient.get().localAudioLabel():s.connectionStatus();
        renderer.draw(ForgeCanvas.INSTANCE,layout,state,s.lyrics(),s.viewPositionMs(),state.buffering()&&health.isBlank()?"Carregando...":health);

        syncControls();
    }
    @Override protected void mouseClicked(int x,int y,int b)throws IOException{
        super.mouseClicked(x,y,b);
        int right=layout.split();
        if(b!=0||!s.playerMenusAllowed())return;
        if(x>=8&&x<right-5&&y>=PlayerScreenLayout.LIST_Y&&y<PlayerScreenLayout.LIST_Y+rowCount()*PlayerScreenLayout.ROW_H){
            int idx=offset+(y-PlayerScreenLayout.LIST_Y)/PlayerScreenLayout.ROW_H;if(idx>=rows.size())return;
            SearchItem item=rows.get(idx);
            if(item.uri().startsWith("spotify:playlist:")){
                playlist=item.uri();playlistTitle=item.title();library=true;load(cb->s.playlistTracks(item.uri(),cb));refresh();
            }else if(PartyClient.get().active())PartyClient.get().add(item);
            else s.play(item.uri(),this::done);
        }else{
            int rw=layout.playerW(),rx=layout.playerX(),barY=layout.progressY();
            if((!PartyClient.get().active()||PartyClient.get().host())&&x>=rx&&x<rx+rw&&y>=barY-4&&y<barY+8)
                s.seek((long)((double)(x-rx)/Math.max(1,rw)*s.viewState().durationMs()));
        }
    }
    @Override public void updateScreen(){
        super.updateScreen();
        if(connectedWidgets!=s.playerMenusAllowed()||premiumWidgets!=s.hasPremium()||partyWidgets!=PartyClient.get().active()){refresh();return;}
        // Submit thumbnails at tick rate and only for visible rows, not at FPS rate.
        for(int i=offset;i<rows.size()&&i<offset+rowCount();i++){
            String url=rows.get(i).imageUrl();
            if(url!=null&&!url.isEmpty())s.loadImage(url);
        }
    }
    @Override protected void keyTyped(char c,int k)throws IOException{
        if(k==Keyboard.KEY_RETURN&&search!=null&&search.isFocused()){loadSearch();return;}
        super.keyTyped(c,k);if(search!=null)query=search.getText();
    }
    @Override public void handleMouseInput()throws IOException{super.handleMouseInput();int wheel=Mouse.getEventDWheel();if(wheel!=0)offset=Math.max(0,Math.min(Math.max(0,rows.size()-rowCount()),offset+(wheel<0?3:-3)));}
    static final class LegacyLoginScreen extends LegacyScreen {
        private final String url;
        LegacyLoginScreen(GuiScreen parent,String url){super(parent);this.url=url;}
        void build(){
            button("Abrir navegador",width/2-75,height/2-24,150,()->{try{Desktop.getDesktop().browse(URI.create(url));}catch(Exception e){message="Copie o link."; }});
            button("Copiar link",width/2-75,height/2,150,()->{setClipboardString(url);message="Link copiado.";});
            button("Voltar",width/2-75,height/2+24,150,this::back);
        }
        void drawContent(int x,int y,float d){heading("Autorize a sua conta Spotify");}
    }
}
