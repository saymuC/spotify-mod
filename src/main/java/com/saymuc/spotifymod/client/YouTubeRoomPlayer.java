package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import static com.saymuc.spotifymod.party.RoomProtocol.validVideoId;

/** Local, visible official IFrame player. No media proxy, no extraction, no hidden autoplay.
 * The browser polls only room timeline metadata. Closing/leaving invalidates the state. */
final class YouTubeRoomPlayer {
    record View(String videoId,long positionMs,boolean playing,int volume,long sequence,long updated){}
    private static final Gson GSON=new Gson();
    private final AtomicReference<View> view=new AtomicReference<>();
    private HttpServer server;
    private ExecutorService executor;
    private String token;
    private volatile long lastPoll;
    private static long now(){return System.nanoTime()/1_000_000;}
    void sync(String id,long position,boolean playing,int volume,long sequence){
        view.set(new View(validVideoId(id)?id:"",Math.max(0,position),playing,VolumeSteps.clamp(volume),sequence,now()));
    }
    boolean recentlyPolled(){return server!=null&&lastPoll>0&&now()-lastPoll<4000;}
    void stop(){view.set(null);lastPoll=0;}
    synchronized URI open()throws IOException{
        if(server==null){
            HttpServer s=HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),8);
            token=UUID.randomUUID().toString();String route="/"+token;
            int port=s.getAddress().getPort();
            executor=new ThreadPoolExecutor(2,2,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(16),
                r->{Thread t=new Thread(r,"room-video-local");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
            s.setExecutor(executor);s.createContext("/",exchange->{
                try{
                    String path=exchange.getRequestURI().getPath();
                    if(!"GET".equals(exchange.getRequestMethod())||!("127.0.0.1:"+port).equals(exchange.getRequestHeaders().getFirst("Host"))||
                        (!path.equals(route)&&!path.equals(route+"/state"))){reply(exchange,404,"text/plain","Not found");return;}
                    if(path.endsWith("/state")){
                        View v=view.get();long n=now();
                        if(v==null||n-v.updated()>4000){reply(exchange,200,"application/json","null");return;}
                        lastPoll=n;long position=v.positionMs()+(v.playing()?Math.max(0,n-v.updated()):0);
                        reply(exchange,200,"application/json",GSON.toJson(new View(v.videoId(),position,v.playing(),v.volume(),v.sequence(),n)));
                    }else reply(exchange,200,"text/html; charset=utf-8",PAGE);
                }finally{exchange.close();}
            });s.start();server=s;
        }
        return URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/"+token);
    }
    synchronized void shutdown(){stop();if(server!=null){server.stop(0);server=null;executor.shutdownNow();}}
    private static void reply(HttpExchange e,int status,String type,String body)throws IOException{
        var h=e.getResponseHeaders();h.set("Content-Type",type);h.set("Cache-Control","no-store");h.set("X-Content-Type-Options","nosniff");
        h.set("Referrer-Policy","strict-origin-when-cross-origin");
        h.set("Content-Security-Policy","default-src 'self'; script-src 'self' 'unsafe-inline' https://www.youtube.com https://s.ytimg.com; frame-src https://www.youtube.com; style-src 'unsafe-inline'; img-src 'self' https://i.ytimg.com; frame-ancestors 'none'; base-uri 'none'");
        byte[] b=body.getBytes(StandardCharsets.UTF_8);e.sendResponseHeaders(status,b.length);e.getResponseBody().write(b);
    }
    static final String PAGE="""
        <!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Salas de música — vídeo</title><style>
        body{background:#101616;color:#ecf4ee;font:16px system-ui;margin:24px;max-width:720px}
        #player{width:100%;aspect-ratio:16/9;min-width:200px;min-height:200px}
        button{background:#144a34;color:white;border:1px solid #329868;border-radius:8px;padding:10px 15px;cursor:pointer}
        </style></head><body><h1>Salas de música</h1><p>Player oficial do YouTube. Mantenha esta janela visível. Anúncios, versões diferentes e restrições podem afetar a sincronização.</p>
        <button id="enable" disabled>Ativar vídeo da sala</button><p id="status" role="status">Carregando player...</p>
        <div id="player"></div><script src="https://www.youtube.com/iframe_api"></script>
        <script>
        let player,ready=false,enabled=false,last='',sequence=-1,busy=false,blocked=false,failed='',lastSeek=0;
        const button=document.getElementById('enable'),status=document.getElementById('status');
        const visible=()=>document.visibilityState==='visible'&&document.hasFocus();
        const pause=()=>{if(ready)player.pauseVideo();};
        function onYouTubeIframeAPIReady(){
          player=new YT.Player('player',{width:'100%',height:'100%',playerVars:{origin:location.origin,playsinline:1,controls:1},
            events:{onReady:()=>{ready=true;button.disabled=false;status.textContent='Pronto. Ative o vídeo da sala.';},
              onError:()=>{failed=last;pause();status.textContent='Vídeo indisponível.';},
              onAutoplayBlocked:()=>{blocked=true;enabled=false;pause();status.textContent='Clique no botão para retomar.';}}});
        }
        button.onclick=()=>{enabled=true;blocked=false;failed='';last='';poll();};
        document.addEventListener('visibilitychange',()=>{if(!visible())pause();else poll();});
        window.addEventListener('blur',pause);window.addEventListener('focus',poll);window.addEventListener('pagehide',pause);
        async function poll(){
          if(busy||!ready)return;busy=true;
          try{
            const res=await fetch(location.pathname+'/state',{cache:'no-store',signal:AbortSignal.timeout(2500)});
            if(!res.ok)throw new Error();
            const s=await res.json();
            if(!s||!s.videoId){pause();last='';status.textContent='Nenhum vídeo disponível na sala.';return;}
            if(!enabled||blocked||!visible()){pause();return;}
            if(failed===s.videoId){pause();return;}
            if(s.videoId!==last){
              last=s.videoId;sequence=s.sequence;player.setVolume(s.volume);
              if(s.playing)player.loadVideoById({videoId:last,startSeconds:s.positionMs/1000});
              else player.cueVideoById({videoId:last,startSeconds:s.positionMs/1000});
              lastSeek=performance.now();
            }else{
              player.setVolume(s.volume);
              if((sequence!==s.sequence||Math.abs(player.getCurrentTime()-s.positionMs/1000)>2.5)&&performance.now()-lastSeek>2000){
                player.seekTo(s.positionMs/1000,true);lastSeek=performance.now();
              }
              sequence=s.sequence;
              if(!s.playing)pause();else if(player.getPlayerState()===YT.PlayerState.PAUSED||player.getPlayerState()===YT.PlayerState.CUED)player.playVideo();
            }
            status.textContent=s.playing?'Acompanhando a sala.':'Sala em pausa.';
          }catch(e){pause();status.textContent='Conexão com o jogo interrompida.';}finally{busy=false;}
        }
        setInterval(poll,1000);
        </script></body></html>
        """;
}
