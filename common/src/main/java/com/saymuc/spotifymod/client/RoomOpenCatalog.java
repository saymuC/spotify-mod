package com.saymuc.spotifymod.client;

import com.google.gson.*;
import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.LongSupplier;

/** Zero-configuration discovery restricted to an exact MusicBrainz recording relationship
 * and a Commons audio recording explicitly marked public domain or CC0, with matching duration.
 * Metadata searches can propose candidates, but an exact Spotify recording relationship is required.
 * Never uses arbitrary media URLs or commercial audio providers. */
final class RoomOpenCatalog implements RoomAudioSource {
    private static final String MB="https://musicbrainz.org/ws/2/", COMMONS="https://commons.wikimedia.org/w/api.php";
    private static final String AGENT="Spotify-Mod-Room-Audio/0.1 (https://github.com/saymuC/spotify-mod)";
    private static final long MAX_MEDIA=160L*1024*1024, TTL=5*60_000L;
    private static final int MAX_JSON=1024*1024, CAPACITY=128;
    interface Transport {
        JsonObject json(URI uri)throws IOException;
        Media media(URI uri,long size)throws IOException;
    }
    private record Key(String uri,long duration){}
    private record Match(URI url,long size){}
    private record Cached(Optional<Match> match,long expires){}
    private final Transport transport;
    private final LongSupplier clock;
    private final LinkedHashMap<Key,Cached> cache=new LinkedHashMap<>(16,.75f,true);
    RoomOpenCatalog(){this(new HttpTransport(),()->System.nanoTime()/1_000_000);}
    RoomOpenCatalog(Transport transport,LongSupplier clock){this.transport=transport;this.clock=clock;}
    @Override public boolean configured(){return true;}
    synchronized void clear(){cache.clear();}
    synchronized int cacheSize(){return cache.size();}
    private synchronized Cached cached(Key key){
        Cached old=cache.get(key);if(old!=null&&clock.getAsLong()>=old.expires){cache.remove(key);return null;}return old;
    }
    private synchronized void remember(Key key,Optional<Match> match){
        cache.put(key,new Cached(match,clock.getAsLong()+TTL));
        while(cache.size()>CAPACITY){var it=cache.keySet().iterator();it.next();it.remove();}
    }
    @Override public Media open(Track track,long position)throws IOException{
        if(track==null||!SpotifyUri.isCanonicalTrack(track.uri())||track.durationMs()<1000||track.durationMs()>3_600_000||position<0||position>=track.durationMs())
            throw new RoomAudioPlayback.Unavailable("Faixa inválida");
        Key key=new Key(track.uri(),track.durationMs());Cached cached=cached(key);
        Optional<Match> match;
        if(cached==null){match=discover(track);remember(key,match);}else match=cached.match;
        if(match.isEmpty())throw new RoomAudioPlayback.Unavailable("Sem gravação aberta correspondente");
        try{return transport.media(match.get().url,match.get().size);}
        catch(RoomAudioPlayback.Unavailable absent){synchronized(this){cache.remove(key);}throw absent;}
    }
    private Optional<Match> discover(Track track)throws IOException{
        String spotify="https://open.spotify.com/track/"+track.uri().substring("spotify:track:".length());
        JsonObject link=transport.json(URI.create(MB+"url?resource="+encode(spotify)+"&inc=recording-rels&fmt=json"));
        if(link!=null&&!spotify.equals(string(link,"resource")))return Optional.empty();
        Set<String> recordings=new LinkedHashSet<>();
        for(JsonElement item:array(object(link),"relations")){
            JsonObject rel=object(item),rec=object(rel.get("recording"));
            String id=string(rec,"id");
            if("recording".equals(string(rel,"target-type"))&&!ended(rel)&&id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))recordings.add(id);
        }
        if(recordings.size()>1)return Optional.empty();
        JsonObject recording;
        if(recordings.isEmpty()){
            // Metadata search is only a discovery hint, never proof of recording identity.
            recording=searchRecording(track,spotify);
        }else{
            String id=recordings.iterator().next();
            recording=recording(id,track);
        }
        if(recording==null)return Optional.empty();
        // At most one distinct eligible file; never guess between versions or alternatives.
        Set<String> titles=new LinkedHashSet<>();
        for(JsonElement item:array(recording,"relations")){
            JsonObject rel=object(item);
            if(ended(rel)||!"45d0cbc5-d65b-4e77-bdfd-8a75207cb5c5".equals(string(rel,"type-id"))||!"url".equals(string(rel,"target-type")))continue;
            String title=commonsTitle(string(object(rel.get("url")),"resource"));if(title!=null)titles.add(title);
        }
        if(titles.size()!=1)return Optional.empty();
        String title=titles.iterator().next();
        JsonObject response=transport.json(URI.create(COMMONS+"?action=query&format=json&formatversion=2&prop=imageinfo&titles="+encode(title)
            +"&iiprop=url%7Csize%7Cmime%7Cmediatype%7Cextmetadata&iiextmetadatalanguage=en&iiextmetadatafilter=License%7CLicenseShortName%7CLicenseUrl%7CCopyrighted%7CRestrictions"));
        if(response==null)return Optional.empty();
        JsonArray pages=array(object(response.get("query")),"pages");if(pages.size()!=1)return Optional.empty();
        JsonObject page=object(pages.get(0));
        if(page.has("missing")||page.has("invalid")||!normalizeTitle(title).equals(normalizeTitle(string(page,"title"))))return Optional.empty();
        JsonArray infos=array(page,"imageinfo");if(infos.size()!=1)return Optional.empty();
        JsonObject info=object(infos.get(0));
        if(!audioMime(title,string(info,"mime"))||!"AUDIO".equals(string(info,"mediatype"))||!durationMatches(durationMillis(info),track.durationMs()))return Optional.empty();
        long size=number(info,"size");if(size<=0||size>MAX_MEDIA||!openLicense(object(info.get("extmetadata"))))return Optional.empty();
        URI url=uri(string(info,"url"));
        if(!validMedia(url,title))return Optional.empty();
        return Optional.of(new Match(url,size));
    }
    private JsonObject recording(String id,Track track)throws IOException{
        JsonObject found=transport.json(URI.create(MB+"recording/"+id+"?inc=url-rels&fmt=json"));
        return found!=null&&id.equals(string(found,"id"))&&durationMatches(number(found,"length"),track.durationMs())?found:null;
    }
    private JsonObject searchRecording(Track track,String spotify)throws IOException{
        String title=queryTerm(track.title()),artist=queryTerm(track.artist());
        if(title.isEmpty()||artist.isEmpty())return null;
        String query="recording:"+title+" AND artist:"+artist;
        JsonObject hits=transport.json(URI.create(MB+"recording?query="+encode(query)+"&limit=5&fmt=json"));
        if(hits==null)return null;
        // Prioritize duration-compatible candidates in the provider ranking. Validate at most
        // two. If both confirm the track ID, reject ambiguous identity instead of guessing.
        Set<String> ids=new LinkedHashSet<>();
        for(JsonElement item:array(hits,"recordings")){
            var hit=object(item);String id=string(hit,"id");
            if(id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")&&durationMatches(number(hit,"length"),track.durationMs()))ids.add(id);
            if(ids.size()>=2)break;
        }
        JsonObject verified=null;
        for(String id:ids){
            JsonObject candidate=recording(id,track);
            if(candidate==null)continue;
            boolean exact=false;
            for(JsonElement item:array(candidate,"relations")){
                var rel=object(item);
                if(!ended(rel)&&"url".equals(string(rel,"target-type"))&&spotify.equals(string(object(rel.get("url")),"resource"))){exact=true;break;}
            }
            if(exact){if(verified!=null)return null;verified=candidate;}
        }
        return verified;
    }
    private static String queryTerm(String term){
        if(term==null)return "";
        String clean=term.codePoints().filter(c->!Character.isISOControl(c)).limit(120)
                .collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString().strip();
        if(clean.isEmpty())return "";
        // Inside a quoted Lucene phrase only backslash and quote need escaping.
        return "\""+clean.replace("\\","\\\\").replace("\"","\\\"")+"\"";
    }
    private static String normalizeTitle(String title){return title.replace('_',' ');}
    private static String commonsTitle(String value){
        URI u=uri(value);if(!https(u,"commons.wikimedia.org")||u.getRawQuery()!=null)return null;
        String path=u.getPath();if(path==null||!path.startsWith("/wiki/File:")||path.length()>512||!supportedAudio(path))return null;
        String title=path.substring("/wiki/".length());
        return title.indexOf('/')<0&&title.indexOf('\\')<0&&title.chars().noneMatch(Character::isISOControl)?normalizeTitle(title):null;
    }
    private static String extension(String name){
        int dot=name.lastIndexOf('.');return dot<0?"":name.substring(dot+1).toLowerCase(Locale.ROOT);
    }
    private static boolean supportedAudio(String name){
        return Set.of("mp3","ogg","oga","opus","wav","flac","m4a","aac","webm").contains(extension(name));
    }
    private static boolean audioMime(String name,String mime){
        return switch(extension(name)){
            case "mp3"->"audio/mpeg".equals(mime);
            case "ogg","oga","opus"->Set.of("audio/ogg","application/ogg","audio/opus").contains(mime);
            case "wav"->Set.of("audio/wav","audio/x-wav","audio/vnd.wave").contains(mime);
            case "flac"->Set.of("audio/flac","audio/x-flac").contains(mime);
            case "m4a"->Set.of("audio/mp4","audio/x-m4a","application/mp4").contains(mime);
            case "aac"->Set.of("audio/aac","audio/aacp").contains(mime);
            case "webm"->"audio/webm".equals(mime);
            default->false;
        };
    }
    private static boolean validMedia(URI u,String title){
        if(!https(u,"upload.wikimedia.org")||u.getRawQuery()!=null)return false;
        String path=u.getPath();if(path==null||!path.matches("/wikipedia/commons/[0-9a-f]/[0-9a-f]{2}/[^/]+"))return false;
        return normalizeTitle(path.substring(path.lastIndexOf('/')+1)).equals(normalizeTitle(title.substring(5)));
    }
    private static boolean openLicense(JsonObject meta){
        String shortName=value(meta,"LicenseShortName"),code=value(meta,"License"),licenseUrl=value(meta,"LicenseUrl");
        if(!"False".equalsIgnoreCase(value(meta,"Copyrighted")))return false;
        if(meta.has("Restrictions")){
            JsonElement restriction=object(meta.get("Restrictions")).get("value");
            if(restriction==null||!restriction.isJsonPrimitive()||!restriction.getAsJsonPrimitive().isString()||!restriction.getAsString().isBlank())return false;
        }
        boolean pd="Public domain".equalsIgnoreCase(shortName)&&"pd".equalsIgnoreCase(code);
        boolean cc0="CC0".equalsIgnoreCase(shortName)&&"cc-zero".equalsIgnoreCase(code)&&
            ("https://creativecommons.org/publicdomain/zero/1.0/".equals(licenseUrl)||"http://creativecommons.org/publicdomain/zero/1.0/".equals(licenseUrl));
        return pd||cc0;
    }
    private static boolean durationMatches(long measured,long expected){return measured>=1000&&measured<=3_600_000&&Math.abs(measured-expected)<=Math.min(2000,Math.max(500,expected/100));}
    private static boolean ended(JsonObject rel){
        JsonElement e=rel.get("ended");return e!=null&&(!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isBoolean()||e.getAsBoolean());
    }
    private static URI uri(String s){try{return URI.create(s);}catch(RuntimeException e){return null;}}
    private static boolean https(URI u,String host){return u!=null&&"https".equalsIgnoreCase(u.getScheme())&&host.equalsIgnoreCase(u.getHost())&&u.getUserInfo()==null&&u.getFragment()==null&&u.getPort()==-1;}
    private static String encode(String value){return URLEncoder.encode(value,StandardCharsets.UTF_8);}
    private static JsonObject object(JsonElement e){return e!=null&&e.isJsonObject()?e.getAsJsonObject():new JsonObject();}
    private static JsonArray array(JsonObject o,String name){JsonElement e=o.get(name);return e!=null&&e.isJsonArray()?e.getAsJsonArray():new JsonArray();}
    private static String string(JsonObject o,String name){JsonElement e=o.get(name);return e!=null&&e.isJsonPrimitive()&&e.getAsJsonPrimitive().isString()?e.getAsString():"";}
    private static String value(JsonObject o,String name){return string(object(o.get(name)),"value");}
    private static long number(JsonObject o,String name){try{JsonElement e=o.get(name);return e!=null&&e.isJsonPrimitive()&&e.getAsJsonPrimitive().isNumber()?e.getAsBigDecimal().longValueExact():-1;}catch(RuntimeException e){return -1;}}
    private static long durationMillis(JsonObject info){
        try{JsonElement e=info.get("duration");if(e==null||!e.isJsonPrimitive()||!e.getAsJsonPrimitive().isNumber())return -1;
            double seconds=e.getAsDouble();return Double.isFinite(seconds)&&seconds>=1&&seconds<=3600?Math.round(seconds*1000):-1;
        }catch(RuntimeException e){return -1;}
    }
    private static final class HttpTransport implements Transport {
        private long lastMusicBrainz;
        private synchronized void rateLimit()throws IOException{
            long now=System.nanoTime(),wait=lastMusicBrainz+1_100_000_000L-now;
            if(lastMusicBrainz!=0&&wait>0)try{Thread.sleep((wait+999_999)/1_000_000);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
            lastMusicBrainz=System.nanoTime();
        }
        private HttpURLConnection connect(URI uri,String accept)throws IOException{
            HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection();c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(4000);c.setReadTimeout(4000);c.setRequestProperty("User-Agent",AGENT);c.setRequestProperty("Accept",accept);c.setRequestProperty("Accept-Encoding","identity");return c;
        }
        public JsonObject json(URI uri)throws IOException{
            if(https(uri,"musicbrainz.org"))rateLimit();else if(!https(uri,"commons.wikimedia.org"))throw new IOException("Invalid metadata origin");
            HttpURLConnection c=connect(uri,"application/json");
            try{
                int status=c.getResponseCode();if(status==404||status==410||status==403||status>=300&&status<400)return null;
                if(status!=200)throw new IOException("Metadata provider unavailable");
                if(c.getContentLengthLong()>MAX_JSON)throw new IOException("Metadata limit exceeded");
                try(InputStream in=c.getInputStream()){
                    byte[] bytes=in.readNBytes(MAX_JSON+1);if(bytes.length>MAX_JSON)throw new IOException("Metadata limit exceeded");
                    try{return object(JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)));}catch(JsonParseException e){throw new IOException("Invalid metadata response",e);}
                }
            }finally{c.disconnect();}
        }
        public Media media(URI uri,long size)throws IOException{
            if(!https(uri,"upload.wikimedia.org")||size<=0||size>MAX_MEDIA)
                throw new RoomAudioPlayback.Unavailable("Invalid open recording");
            // Verify the canonical origin and byte length without downloading an audio body.
            // Only after the metadata and licence checks may the extractor receive this URL.
            HttpURLConnection c=connect(uri,"audio/*");c.setRequestMethod("HEAD");
            try{
                int status=c.getResponseCode();
                if(status==404||status==410||status==403||status>=300&&status<400)
                    throw new RoomAudioPlayback.Unavailable("Open recording unavailable");
                if(status!=200)throw new IOException("Open recording provider unavailable");
                String mime=c.getContentType();
                if(mime==null||!audioMime(uri.getPath(),mime.split(";",2)[0].strip().toLowerCase(Locale.ROOT))||c.getContentLengthLong()!=size)
                    throw new RoomAudioPlayback.Unavailable("Open recording changed");
            }finally{c.disconnect();}
            return RoomYtDlp.system().open(uri,size);
        }
    }
}
