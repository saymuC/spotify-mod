package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiScreen;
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
    private final SpotifyService s=ForgeSpotifyMod.service();
    LegacyPlayerScreen(GuiScreen parent){super(parent);}
    static void resetWorld(){request++;rows=List.of();query=playlist=playlistTitle="";offset=0;library=false;}
    @Override void build(){
        button("X",width-26,4,22,this::back);
        button("Config.",4,4,72,()->mc.displayGuiScreen(new LegacySettingsScreen(this)));
        button("Salas de música",80,4,105,()->PartyClient.get().open(this));
        if(!s.playerMenusAllowed()){
            button("Conectar ao Spotify",width/2-90,height/2-10,180,()->login(false));return;
        }
        int left=8,right=Math.max(110,width*2/3),w=right-left-6;
        search=field(query,left,31,Math.max(40,w-67),128);
        button(library?"Voltar":"Buscar",left+w-62,31,62,()->{if(library){library=false;playlist="";loadSearch();}else loadSearch();});
        button("Playlists",left,54,70,()->{library=true;playlist="";load(s::library);});
        if(!playlist.isEmpty()){
            button("Voltar",left+73,54,54,()->{playlist="";load(s::library);});
            button(">",left+130,54,24,()->s.playPlaylist(playlist,false,this::done));
            button("Shuffle",left+157,54,55,()->s.playPlaylist(playlist,true,this::done));
        }
        int bottom=height-39,step=Math.max(24,(width-16)/8);
        button("|<",left,bottom,step-2,s::previous);button("Play / II",left+step,bottom,step-2,s::togglePlayback);
        button(">|",left+2*step,bottom,step-2,s::next);button("-",left+3*step,bottom,step-2,()->s.adjustVolume(false));
        button("+",left+4*step,bottom,step-2,()->s.adjustVolume(true));
        button("Shuffle",left+5*step,bottom,step-2,()->s.setShuffle(!s.isShuffle()));
        button("HUD",left+6*step,bottom,step-2,()->mc.displayGuiScreen(new LegacyPositionScreen(this)));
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
    private int rowCount(){return Math.max(0,(height-75-48)/26);}
    @Override void drawContent(int mx,int my,float delta){
        if(!playlistTitle.isEmpty()&&!playlist.isEmpty())label(playlistTitle,8,18,Math.max(0,width-20),0xFF65D6A4);
        if(!s.playerMenusAllowed()){
            heading("Spotify Mod");drawCenteredString(fontRendererObj,"Conecte uma conta Premium ou participe de uma sala.",width/2,height/2+16,0xFFFFFFFF);return;
        }
        int right=Math.max(110,width*2/3),w=right-14;
        var state=s.viewState();
        for(int i=0;i<rowCount()&&offset+i<rows.size();i++){
            var item=rows.get(offset+i);int y=76+i*26;
            drawRect(8,y,right-5,y+24,0xD923282C);
            if(item.imageUrl()!=null&&!item.imageUrl().isEmpty())ForgeCanvas.INSTANCE.cover(item.imageUrl(),10,y+2,20);
            boolean playing=state.uri().equals(item.uri());
            if(playing){for(int bar=0;bar<3;bar++){int h=(int)(12*PlayingIndicator.height(bar,System.nanoTime(),state.playing()));drawRect(10+bar*3,y+22-h,12+bar*3,y+22,PlayingIndicator.GREEN);}}
            label(item.title(),34,y+3,w-26,playing?0xFF65D6A4:0xFFFFFF);
            label(item.subtitle(),34,y+13,w-26,0xBFC8CC);
        }
        int rw=width-right-6,rx=right+2;
        int size=Math.max(0,Math.min(74,rw-6));
        if(size>0)ForgeCanvas.INSTANCE.cover(state.uri(),rx+(rw-size)/2,32,size);
        int y=37+size;
        label(state.title(),rx,y,rw,0xFF65D6A4);label(state.artist(),rx,y+11,rw,0xFFFFFFFF);
        int barY=y+26;drawRect(rx,barY,rx+rw,barY+4,0xFF455259);
        long pos=s.viewPositionMs();if(state.durationMs()>0)drawRect(rx,barY,rx+(int)(rw*Math.min(1,(double)pos/state.durationMs())),barY+4,0xFF65D6A4);
        label(MiniText.time(pos)+" / "+MiniText.time(state.durationMs()),rx,barY+7,rw,0xFFFFFFFF);
        label("Volume "+state.volume()+"%",rx,barY+18,rw,0xFFFFFFFF);
        var lyrics=s.lyrics();int current=lyrics.indexAt(pos);
        for(int i=Math.max(0,current-1),ly=barY+32; i<lyrics.lines().size()&&ly+10<height-42&&i<Math.max(0,current-1)+8;i++,ly+=11)
            label(lyrics.lines().get(i).text(),rx,ly,rw,i==current?0xFF65D6A4:0xFFAAAAAA);
    }
    @Override protected void mouseClicked(int x,int y,int b)throws IOException{
        super.mouseClicked(x,y,b);
        int right=Math.max(110,width*2/3);
        if(b!=0||!s.playerMenusAllowed())return;
        if(x>=8&&x<right-5&&y>=76&&y<76+rowCount()*26){
            int idx=offset+(y-76)/26;if(idx>=rows.size())return;
            SearchItem item=rows.get(idx);
            if(item.uri().startsWith("spotify:playlist:")){
                playlist=item.uri();playlistTitle=item.title();library=true;load(cb->s.playlistTracks(item.uri(),cb));refresh();
            }else if(PartyClient.get().active())PartyClient.get().add(item);
            else s.play(item.uri(),this::done);
        }else{
            int rw=width-right-6,rx=right+2;
            int barY=37+Math.max(0,Math.min(74,rw-6))+26;
            if(x>=rx&&x<rx+rw&&y>=barY-4&&y<barY+8)
                s.seek((long)((double)(x-rx)/Math.max(1,rw)*s.viewState().durationMs()));
        }
    }
    @Override public void updateScreen(){
        super.updateScreen();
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
