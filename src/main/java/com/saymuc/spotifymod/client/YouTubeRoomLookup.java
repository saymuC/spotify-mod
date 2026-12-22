package com.saymuc.spotifymod.client;

import com.google.gson.*;
import com.saymuc.spotifymod.party.RoomProtocol.Track;
import static com.saymuc.spotifymod.party.RoomProtocol.validVideoId;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Official Data API metadata only; never downloads or inspects media streams.
 * One host-side lookup per distinct entry, with a bounded cache and no credential logging. */
final class YouTubeRoomLookup {
    interface Request { JsonObject get(String path,String query)throws IOException; }
    private record Cached(String id,long until){}
    private final Executor main;
    private final Request request;
    private final boolean enabled;
    private final Map<Track,Cached> cache=new LinkedHashMap<>(128,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Track,Cached> e){return size()>128;}
    };
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(1),r->{Thread t=new Thread(r,"room-video-lookup");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    private Future<?> task;
    YouTubeRoomLookup(Executor main){
        this(main,System.getenv("SPOTIFY_MOD_YOUTUBE_API_KEY"));
    }
    private YouTubeRoomLookup(Executor main,String key){
        this(main,key!=null&&!key.isBlank(),(path,query)->fetch(path,query,key));
    }
    YouTubeRoomLookup(Executor main,boolean enabled,Request request){this.main=main;this.enabled=enabled;this.request=request;}
    boolean enabled(){return enabled;}
    void lookup(Track track,Consumer<String> done){
        cancel();
        if(!enabled){done.accept("");return;}
        try{task=worker.submit(()->{
            String id="";
            Cached cached=cache.get(track);
            if(cached!=null&&cached.until()>System.nanoTime())id=cached.id();
            else{
                try{id=match(track,request);cache.put(track,new Cached(id,System.nanoTime()+TimeUnit.MINUTES.toNanos(30)));}
                catch(IOException|RuntimeException ignored){/* no credentials or URLs in logs */}
            }
            if(!Thread.currentThread().isInterrupted()){String result=id;main.execute(()->done.accept(result));}
        });}catch(RejectedExecutionException e){done.accept("");}
    }
    void cancel(){if(task!=null){task.cancel(true);task=null;}worker.purge();}
    void shutdown(){cancel();worker.shutdownNow();}
    static String match(Track t,Request request)throws IOException{
        if(t==null||t.title()==null||t.artist()==null||t.title().isBlank()||t.artist().isBlank()||t.durationMs()<1000)return "";
        JsonArray hits=items(request.get("search","part=snippet&type=video&videoEmbeddable=true&maxResults=5&q="+encode(t.artist()+" "+t.title())));
        var ids=new LinkedHashSet<String>();
        for(JsonElement e:hits){
            if(ids.size()>=5)break;
            try{String id=e.getAsJsonObject().getAsJsonObject("id").get("videoId").getAsString();if(validVideoId(id))ids.add(id);}
            catch(RuntimeException ignored){}
        }
        if(ids.isEmpty())return "";
        JsonArray videos=items(request.get("videos","part=snippet,contentDetails,status&id="+encode(String.join(",",ids))));
        String best="";long bestDelta=Long.MAX_VALUE;
        for(JsonElement e:videos){
            try{
                JsonObject v=e.getAsJsonObject(),s=v.getAsJsonObject("snippet"),status=v.getAsJsonObject("status");
                String id=v.get("id").getAsString();
                if(!ids.contains(id)||!status.get("embeddable").getAsBoolean()||!"public".equals(status.get("privacyStatus").getAsString())
                        ||!"none".equals(s.get("liveBroadcastContent").getAsString()))continue;
                long length=Duration.parse(v.getAsJsonObject("contentDetails").get("duration").getAsString()).toMillis();
                long delta=Math.abs(length-t.durationMs());
                if(length<=0||delta>Math.min(4000,Math.max(1000,t.durationMs()/50)))continue;
                String title=normalize(s.get("title").getAsString()),artist=normalize(t.artist()),song=normalize(t.title()),channel=normalize(s.get("channelTitle").getAsString());
                title=title.replaceFirst(" (official (music )?video|official audio|audio|lyrics|lyric video)$","");
                // Require title and artist, not a loose duration match. Reject alternate versions.
                boolean artistChannel=channel.equals(artist)||channel.equals(artist+" topic")||channel.equals(artist+"vevo");
                if(!((title.equals(song)&&artistChannel)||title.equals(artist+" "+song)||title.equals(song+" "+artist)))continue;
                if(delta<bestDelta){best=id;bestDelta=delta;}
            }catch(RuntimeException ignored){}
        }
        return best;
    }
    private static JsonArray items(JsonObject obj)throws IOException{
        if(obj==null||!obj.has("items")||!obj.get("items").isJsonArray())throw new IOException("Invalid response");
        return obj.getAsJsonArray("items");
    }
    static String normalize(String value){return Normalizer.normalize(value,Normalizer.Form.NFKD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").strip();}
    private static String encode(String value){return URLEncoder.encode(value,StandardCharsets.UTF_8);}
    private static JsonObject fetch(String path,String query,String key)throws IOException{
        if(!Set.of("search","videos").contains(path)||key==null||key.isBlank())throw new IOException("API unavailable");
        HttpURLConnection connection=(HttpURLConnection)URI.create("https://www.googleapis.com/youtube/v3/"+path+"?"+query+"&key="+encode(key)).toURL().openConnection();
        connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(5000);connection.setReadTimeout(5000);
        try{
            if(connection.getResponseCode()!=200)throw new IOException("API error");
            try(InputStream stream=connection.getInputStream()){
                byte[] bytes=stream.readNBytes(512*1024+1);
                if(bytes.length>512*1024)throw new IOException("Response too large");
                return JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            }
        }finally{connection.disconnect();}
    }
}
