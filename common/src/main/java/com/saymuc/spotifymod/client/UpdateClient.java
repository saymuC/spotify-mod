package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.update.*;
import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.net.URI;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Client-thread state; network IO is performed by at most one daemon worker. */
final class UpdateClient {
    private static boolean running,failed,attempted;
    private static long lastAttempt;
    private static UpdateCatalog.Result result;
    private static String notified="";
    private UpdateClient(){}
    static void tick(){
        check(false);
        if(result!=null&&result.status==UpdateCatalog.Status.AVAILABLE&&!result.version.equals(notified)){
            notified=result.version;
            ClientPlatform.get().updateNotice((result.preview?"Preview ":"Spotify Mod ")+result.version+" disponível! /spotify updates");
        }
    }
    static void check(boolean manual){
        if(running||Boolean.getBoolean("spotify.update.offline"))return;
        long delay=manual?30:failed?1800:21600;
        if(attempted&&System.nanoTime()-lastAttempt<TimeUnit.SECONDS.toNanos(delay))return;
        ClientPlatform platform=ClientPlatform.get();
        UpdateCatalog.Target target="FABRIC_1.21.11".equals(platform.reportPlatform())?UpdateCatalog.Target.FABRIC:UpdateCatalog.Target.FORGE;
        String installed=platform.reportVersion();
        attempted=true;lastAttempt=System.nanoTime();running=true;
        Thread worker=new Thread(()->{
            UpdateCatalog.Result loaded=null;
            try{
                loaded=UpdateCatalog.read(UpdateFetch.fetch(),target,installed);
                // Prefer published, compatible releases; preview is a separate, explicit track.
                if(loaded.status==UpdateCatalog.Status.DISABLED)loaded=UpdateCatalog.readPreview(UpdateFetch.fetchPreview(),target,installed);
            }catch(Exception ignored){loaded=null;}
            final UpdateCatalog.Result value=loaded;
            platform.execute(()->{running=false;failed=value==null;result=value;lastAttempt=System.nanoTime();});
        },"spotify-update-check");
        worker.setDaemon(true);worker.start();
    }
    static View view(Runnable close,Consumer<URI> open){check(true);return new View(close,open);}
    static final class View extends UiNode {
        private final Label title=new Label("Atualizações do Spotify Mod",Label.Role.HEADING).fit();
        private final Label installed=new Label("Versão instalada: "+ClientPlatform.get().reportVersion(),Label.Role.BODY).fit();
        private final Label status=new Label("",Label.Role.BODY).fit();
        private final Label note=new Label("Atualize manualmente pela plataforma de mods.",Label.Role.MUTED).fit();
        private final Button testNotice=new Button("Testar aviso",Button.Kind.SECONDARY,()->ClientPlatform.get().updateNotice("Teste de atualização do Spotify Mod (simulação)."));
        private final Button retry=new Button("Verificar novamente",Button.Kind.SECONDARY,()->check(true));
        private final Map<String,Button> links=new LinkedHashMap<>();
        private final Button back;
        View(Runnable close,Consumer<URI> open){
            add(title);add(installed);add(status);add(note);
            for(String provider:Arrays.asList("modrinth","curseforge","github")){
                String label=provider.equals("modrinth")?"Modrinth":provider.equals("curseforge")?"CurseForge":"GitHub";
                Button b=new Button(label,Button.Kind.SECONDARY,()->{
                    URI url=result==null?null:result.links.get(provider);
                    if(!running&&url!=null&&result.status==UpdateCatalog.Status.AVAILABLE)try{open.accept(url);}catch(RuntimeException ex){ClientPlatform.get().notice("Não foi possível abrir o navegador.");}
                });
                links.put(provider,b);add(b);
            }
            add(retry);add(testNotice);back=new Button("Voltar",Button.Kind.PRIMARY,close);add(back);refresh();
        }
        void refresh(){
            status.setText(Boolean.getBoolean("spotify.update.offline")?"Verificação desativada.":running?"Verificando versões…":failed?"Não foi possível verificar. Tente novamente em instantes.":result==null||result.status==UpdateCatalog.Status.DISABLED?"Nenhuma publicação disponível para esta versão.":result.status==UpdateCatalog.Status.AVAILABLE?(result.preview?"Nova preview: ":"Nova versão: ")+result.version:result.preview?"Você está na preview atual.":"Você está atualizado.");
            note.setText(result!=null&&result.preview?"Preview: builds de teste no GitHub Actions.":"Atualize manualmente pela plataforma de mods.");
            links.get("github").setLabel(result!=null&&result.preview?"Builds de teste":"GitHub");
            boolean available=!running&&result!=null&&result.status==UpdateCatalog.Status.AVAILABLE;
            for(Map.Entry<String,Button> e:links.entrySet())e.getValue().setVisible(available&&result.links.containsKey(e.getKey()));
            retry.setEnabled(!Boolean.getBoolean("spotify.update.offline")&&!running&&(!attempted||System.nanoTime()-lastAttempt>=TimeUnit.SECONDS.toNanos(30)));
        }
        @Override protected void layoutChildren(){
            Rect r=bounds().inset(8);int w=Math.min(320,r.width),x=r.x+(r.width-w)/2;
            int y=r.y;
            for(UiNode n:Arrays.asList(title,installed,status,note)){n.layout(new Rect(x,y,w,20));y+=21;}
            int count=0;for(Button b:links.values())if(b.visible())count++;
            int i=0;for(Button b:links.values())if(b.visible()){
                int start=i*w/count,end=++i*w/count;b.layout(new Rect(x+start,y,Math.max(0,end-start-2),22));
            }
            int half=Math.max(0,(w-4)/2);
            retry.layout(new Rect(x,r.bottom()-48,half,22));
            testNotice.layout(new Rect(x+half+4,r.bottom()-48,Math.max(0,w-half-4),22));
            back.layout(new Rect(x,r.bottom()-22,w,22));
        }
        @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
    }
}
