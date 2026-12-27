package com.saymuc.spotifymod.client;

import com.google.gson.*;
import com.saymuc.spotifymod.party.RoomProtocol.Track;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;

/** Real API response shapes, synthetic identities only; never contacts remote recordings. */
class RoomOpenCatalogTest {
    private static final String ID="00000000-0000-0000-0000-000000000001", SPOTIFY="https://open.spotify.com/track/0000000000000000000001";
    private static final String FILE="https://commons.wikimedia.org/wiki/File:Synthetic_fixture.mp3", MEDIA="https://upload.wikimedia.org/wikipedia/commons/a/ab/Synthetic_fixture.mp3";
    private static final Track TRACK=new Track("spotify:track:0000000000000000000001","ignored title","ignored artist","",2000);
    private static JsonObject parse(String json){return JsonParser.parseString(json).getAsJsonObject();}
    private static final class Fake implements RoomOpenCatalog.Transport {
        int jsonCalls,mediaCalls;boolean failed;String extension="mp3";byte[] data={1,2,3};
        JsonObject link=parse("{\"resource\":\""+SPOTIFY+"\",\"relations\":[{\"target-type\":\"recording\",\"ended\":false,\"recording\":{\"id\":\""+ID+"\"}}]}");
        JsonObject recording=parse("{\"id\":\""+ID+"\",\"length\":2000,\"relations\":[{\"target-type\":\"url\",\"type-id\":\"45d0cbc5-d65b-4e77-bdfd-8a75207cb5c5\",\"ended\":false,\"url\":{\"resource\":\""+FILE+"\"}}]}");
        JsonObject commons=parse("{\"query\":{\"pages\":[{\"title\":\"File:Synthetic fixture.mp3\",\"imageinfo\":[{\"url\":\""+MEDIA+"\",\"mime\":\"audio/mpeg\",\"mediatype\":\"AUDIO\",\"size\":3,\"duration\":2.01,\"extmetadata\":{\"License\":{\"value\":\"pd\"},\"LicenseShortName\":{\"value\":\"Public domain\"},\"Copyrighted\":{\"value\":\"False\"},\"Restrictions\":{\"value\":\"\"}}}]}]}}");
        JsonObject info(){return commons.getAsJsonObject("query").getAsJsonArray("pages").get(0).getAsJsonObject().getAsJsonArray("imageinfo").get(0).getAsJsonObject();}
        JsonObject license(){return info().getAsJsonObject("extmetadata");}
        public JsonObject json(URI uri)throws IOException{
            jsonCalls++;if(failed)throw new IOException("temporary");
            assertFalse(uri.toString().contains("ignored"),"no fuzzy search metadata sent");
            if(uri.getHost().equals("musicbrainz.org")){
                if(uri.getPath().equals("/ws/2/url")){assertTrue(uri.getQuery().startsWith("resource=https://open.spotify.com/track/"));return link;}
                assertEquals("/ws/2/recording/"+ID,uri.getPath());return recording;
            }
            assertEquals("commons.wikimedia.org",uri.getHost());assertTrue(uri.getQuery().contains("titles=File:Synthetic+fixture."+extension)||uri.getQuery().contains("titles=File:Synthetic fixture."+extension));return commons;
        }
        public RoomAudioSource.Media media(URI uri,long size){
            mediaCalls++;assertEquals(URI.create(MEDIA.replace(".mp3","."+extension)),uri);assertEquals(data.length,size);
            return new RoomAudioSource.Media(){final InputStream stream=new ByteArrayInputStream(data);public InputStream input(){return stream;}public long startMs(){return 0;}public void close()throws IOException{stream.close();}};
        }
    }
    @Test void exactRecordingAndCache()throws Exception{
        Fake fake=new Fake();AtomicLong clock=new AtomicLong();RoomOpenCatalog catalog=new RoomOpenCatalog(fake,clock::get);
        assertTrue(catalog.configured());
        try(var media=catalog.open(TRACK,500)){assertEquals(0,media.startMs());assertEquals(1,media.input().read());}
        try(var media=catalog.open(TRACK,1000)){assertEquals(0,media.startMs());}
        assertEquals(3,fake.jsonCalls);assertEquals(2,fake.mediaCalls);
        clock.set(300001);try(var media=catalog.open(TRACK,0)){}assertEquals(6,fake.jsonCalls);
        catalog.clear();assertEquals(0,catalog.cacheSize());
    }
    @Test void automaticResolutionFeedsRealDecoder()throws Exception{
        Fake fake=new Fake();try(InputStream fixture=getClass().getResourceAsStream("/room-audio-sine.mp3")){assertNotNull(fixture);fake.data=fixture.readAllBytes();}
        fake.info().addProperty("size",fake.data.length);
        var resolver=new RoomAudioResolver(List.of(new RoomOpenCatalog(fake,()->0L)));
        var engine=new RoomAudioEngine(resolver,RoomLavaMp3::decode,RoomFfmpeg::decode);
        var target=new RoomAudioPlayback.Target(UUID.randomUUID(),TRACK,0,true,1,0,50);
        try(var decoder=engine.open(target,0).decoder()){
            double duration=0;int peak=0;RoomAudioPlayback.Frame frame;
            while((frame=decoder.next())!=null){duration+=frame.duration();for(int i=0;i<frame.count();i++)peak=Math.max(peak,Math.abs((int)frame.samples()[i]));}
            assertTrue(duration>1700&&duration<2500);assertTrue(peak>100);assertEquals(3,fake.jsonCalls);
        }
    }
    @Test void rankedMetadataCandidatesRequireExactRecordingLink()throws Exception{
        Fake f=new Fake();
        String other="00000000-0000-0000-0000-000000000002";
        JsonObject wrong=f.recording.deepCopy();wrong.addProperty("id",other);
        JsonObject verified=f.recording.deepCopy();
        JsonObject relation=parse("{\"target-type\":\"url\",\"url\":{\"resource\":\""+SPOTIFY+"\"}}");
        verified.getAsJsonArray("relations").add(relation);
        RoomOpenCatalog.Transport t=new RoomOpenCatalog.Transport(){
            public JsonObject json(URI u)throws IOException{
                if(u.getPath().equals("/ws/2/url"))return null;
                if(u.getPath().equals("/ws/2/recording")){
                    assertTrue(u.getQuery().contains("recording:"));assertTrue(u.getQuery().contains("artist:"));
                    return parse("{\"recordings\":[{\"id\":\""+other+"\",\"length\":2000},{\"id\":\""+ID+"\",\"length\":2000}]}");
                }
                if(u.getPath().equals("/ws/2/recording/"+other))return wrong;
                if(u.getPath().equals("/ws/2/recording/"+ID))return verified;
                return f.json(u);
            }
            public RoomAudioSource.Media media(URI u,long size)throws IOException{return f.media(u,size);}
        };
        try(var media=new RoomOpenCatalog(t,()->0).open(TRACK,0)){assertEquals(1,f.mediaCalls);}
        // A same-duration cover whose metadata is ranked first must not be played.
        verified.getAsJsonArray("relations").remove(relation);
        assertThrows(RoomAudioPlayback.Unavailable.class,()->new RoomOpenCatalog(t,()->0).open(TRACK,0));
        assertEquals(1,f.mediaCalls);
    }
    @Test void automaticDiscoveryAcceptsVerifiedAdditionalAudioContainers()throws Exception{
        String[] extensions={"ogg","webm","m4a","flac","wav"};
        String[] mimes={"audio/ogg","audio/webm","audio/mp4","audio/flac","audio/wav"};
        for(int i=0;i<extensions.length;i++){
            Fake f=new Fake();f.extension=extensions[i];
            f.recording.getAsJsonArray("relations").get(0).getAsJsonObject().getAsJsonObject("url").addProperty("resource",FILE.replace(".mp3","."+f.extension));
            f.info().addProperty("url",MEDIA.replace(".mp3","."+f.extension));f.info().addProperty("mime",mimes[i]);
            f.commons.getAsJsonObject("query").getAsJsonArray("pages").get(0).getAsJsonObject().addProperty("title","File:Synthetic fixture."+f.extension);
            try(var media=new RoomOpenCatalog(f,()->0).open(TRACK,0)){assertEquals(1,f.mediaCalls);}
            f.license().getAsJsonObject("Copyrighted").addProperty("value","True");reject(f);
        }
    }
    @Test void cc0AndNoUnverifiedMedia()throws Exception{
        Fake f=new Fake();f.license().getAsJsonObject("License").addProperty("value","cc-zero");f.license().getAsJsonObject("LicenseShortName").addProperty("value","CC0");
        JsonObject url=new JsonObject();url.addProperty("value","https://creativecommons.org/publicdomain/zero/1.0/");f.license().add("LicenseUrl",url);
        try(var media=new RoomOpenCatalog(f,()->0L).open(TRACK,0)){assertEquals(1,f.mediaCalls);}
        f.license().getAsJsonObject("Copyrighted").addProperty("value","True");reject(f);
    }
    @Test void wrongTrackDurationLicenseHostAndAmbiguity()throws Exception{
        Fake f=new Fake();f.link.addProperty("resource",SPOTIFY+"x");reject(f);
        f=new Fake();f.recording.addProperty("length",30000);reject(f);
        f=new Fake();f.info().addProperty("duration",10);reject(f);
        f=new Fake();f.license().getAsJsonObject("License").addProperty("value","all-rights-reserved");reject(f);
        f=new Fake();f.license().getAsJsonObject("Restrictions").addProperty("value","Non-commercial");reject(f);
        f=new Fake();f.info().addProperty("url",MEDIA.replace("upload.wikimedia.org","upload.wikimedia.org.example.net"));reject(f);
        f=new Fake();f.info().addProperty("url",MEDIA.replace("Synthetic_fixture","Other_recording"));reject(f);
        f=new Fake();f.info().addProperty("size",Long.MAX_VALUE);reject(f);
        f=new Fake();f.info().addProperty("mime","audio/ogg");reject(f);
        f=new Fake();f.recording.getAsJsonArray("relations").get(0).getAsJsonObject().getAsJsonObject("url").addProperty("resource","https://example.org/stream.mp3");reject(f);
        f=new Fake();JsonObject second=f.link.getAsJsonArray("relations").get(0).getAsJsonObject().deepCopy();second.getAsJsonObject("recording").addProperty("id","00000000-0000-0000-0000-000000000002");f.link.getAsJsonArray("relations").add(second);reject(f);
    }
    @Test void negativeCacheBoundAndTransientFailure()throws Exception{
        Fake f=new Fake();f.link.addProperty("resource","unknown");RoomOpenCatalog catalog=new RoomOpenCatalog(f,()->0L);
        for(int i=1;i<=140;i++){Track t=new Track(String.format(Locale.ROOT,"spotify:track:%022d",i),"x","x","",2000);assertThrows(RoomAudioPlayback.Unavailable.class,()->catalog.open(t,0));}
        assertEquals(128,catalog.cacheSize());int count=f.jsonCalls;
        Track last=new Track(String.format(Locale.ROOT,"spotify:track:%022d",140),"x","x","",2000);assertThrows(RoomAudioPlayback.Unavailable.class,()->catalog.open(last,0));assertEquals(count,f.jsonCalls);
        Fake retry=new Fake();retry.failed=true;RoomOpenCatalog source=new RoomOpenCatalog(retry,()->0L);assertThrows(IOException.class,()->source.open(TRACK,0));assertEquals(0,source.cacheSize());retry.failed=false;
        try(var media=source.open(TRACK,0)){assertEquals(1,retry.mediaCalls);}
    }
    private static void reject(Fake f){int before=f.mediaCalls;RoomOpenCatalog catalog=new RoomOpenCatalog(f,()->0);assertThrows(RoomAudioPlayback.Unavailable.class,()->catalog.open(TRACK,0));assertEquals(before,f.mediaCalls);}
}
