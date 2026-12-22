package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.net.URI;
import static org.junit.jupiter.api.Assertions.*;

class AudiusApiTest {
    @Test void searchFiltersPublicTracks()throws Exception{
        String json="""
            {"data":[
                {"id":"abc123","title":"Public fixture","user":{"name":"Artist"},"duration":180,"stream_conditions":null},
                {"id":"abc123","title":"Duplicate","user":{"name":"Artist"},"duration":180},
                {"id":"paid","title":"Paid","user":{"name":"Artist"},"duration":180,"stream_conditions":{"usdc_purchase":{}}},
                {"id":"gated","title":"Gated","user":{"name":"Artist"},"duration":180,"is_stream_gated":true},
                {"id":"private","title":"Private","user":{"name":"Artist"},"duration":180,"is_unlisted":true},
                {"id":"noaccess","title":"Blocked","user":{"name":"Artist"},"duration":180,"access":{"stream":false}},
                {"id":"bad/uri","title":"Bad","user":{"name":"Artist"},"duration":180},
                {"id":"large","title":"Large","user":{"name":"Artist"},"duration":999999},
                {"id":"broken"}
            ]}
            """;
        var rows=AudiusApi.parse(json);
        assertEquals(1,rows.size());assertEquals("audius:track:abc123",rows.getFirst().uri());
        assertEquals(180_000,rows.getFirst().durationMs());assertEquals("Artist",rows.getFirst().subtitle());
        assertThrows(IOException.class,()->AudiusApi.parse("{\"data\":null}"));
    }
    @Test void endpointValidation()throws Exception{
        var query=AudiusApi.searchUri("a&limit=999 #ç");
        assertEquals("api.audius.co",query.getHost());assertTrue(query.getRawQuery().contains("%26limit%3D999"));
        assertEquals("https://api.audius.co/v1/tracks/abc123/stream",AudiusApi.streamUri("audius:track:abc123").toString());
        assertThrows(IllegalArgumentException.class,()->AudiusApi.streamUri("audius:track:../foo"));
        assertThrows(IllegalArgumentException.class,()->AudiusApi.streamUri("spotify:track:0000000000000000000001"));
        for(String u:new String[]{"http://example.com/","https://127.0.0.1/","https://[::1]/","https://10.0.0.2/","https://user@example.com/","https://example.com:99/"})
            assertThrows(IOException.class,()->AudiusApi.validateEndpoint(URI.create(u)),u);
    }
    @Test void oversizedId3IsRejectedBeforeDecoderAllocation()throws Exception{
        byte[] id3={'I','D','3',4,0,0,127,127,127,127};
        assertThrows(IOException.class,()->AudiusMp3.decode(new ByteArrayInputStream(id3)));
    }
    @Test void actualMp3DecodesIntoPcm()throws Exception{
        try(InputStream in=getClass().getResourceAsStream("/audius-sine-fixture.mp3")){
            assertNotNull(in);
            try(var d=AudiusMp3.decode(in)){
                double duration=0;long peak=0;int count=0;AudiusPlayback.Frame frame;
                while((frame=d.next())!=null){
                    for(int i=0;i<frame.count();i++)peak=Math.max(peak,Math.abs((int)frame.samples()[i]));
                    duration+=frame.duration();count++;
                }
                assertTrue(duration>=1900&&duration<=2300,"Decoded duration: "+duration);
                assertTrue(count>60&&peak>500,"Synthetic audible PCM");
            }
        }
    }
}
