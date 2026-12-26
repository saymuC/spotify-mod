package com.saymuc.spotifymod.client;

import com.google.gson.*;
import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Locale;

/** Only a locally configured, authorized media origin may serve guests. Room metadata can
 * never select a URL, access a private network endpoint or pass credentials to the source. The configured origin is an explicit local trust decision. */
final class RoomAudioEndpoint implements RoomAudioSource {
    static final long MAX_BYTES=160L*1024*1024, MAX_DURATION=3_600_000L;
    private final URI endpoint;
    record Stream(InputStream input,long startMs) implements RoomAudioSource.Media {public void close()throws IOException{input.close();}}
    RoomAudioEndpoint(URI endpoint){this.endpoint=endpoint==null?null:validate(endpoint);}
    @Override public boolean configured(){return endpoint!=null;}
    static RoomAudioEndpoint load(Path config){
        try{
            String value=System.getenv("SPOTIFY_MOD_ROOM_AUDIO_ENDPOINT");
            if(value==null||value.isBlank()){
                if(Files.isRegularFile(config)){
                    if(Files.size(config)>8192)return new RoomAudioEndpoint(null);
                    JsonObject doc=JsonParser.parseString(Files.readString(config)).getAsJsonObject();
                    value=doc.has("endpoint")?doc.get("endpoint").getAsString():"";
                }else{
                    // A managed build can choose its authorized public source once for all clients.
                    // An explicit local file (even empty) overrides the packaged default.
                    value=RoomDeployment.defaultAudioEndpoint();
                }
            }
            return new RoomAudioEndpoint(value.isBlank()?null:URI.create(value.strip()));
        }catch(IOException|RuntimeException e){return new RoomAudioEndpoint(null);}
    }
    static URI validate(URI uri){
        String host=uri.getHost(),scheme=uri.getScheme();
        boolean https="https".equalsIgnoreCase(scheme);
        // Explicit loopback only for local-development fixtures; never plain HTTP remotely.
        boolean loopback="http".equalsIgnoreCase(scheme)&&"127.0.0.1".equals(host);
        if(host==null||(!https&&!loopback)||uri.getUserInfo()!=null||uri.getFragment()!=null||uri.getRawQuery()!=null||
                uri.getRawPath()==null||uri.getRawPath().isBlank()||uri.getPort()>65535)
            throw new IllegalArgumentException("Invalid authorized audio endpoint");
        return uri;
    }
    private static String encode(String text){return URLEncoder.encode(text,StandardCharsets.UTF_8);}
    URI request(Track track,long position)throws IOException{
        if(!configured())throw new RoomAudioPlayback.Unavailable("Fonte não configurada");
        if(track==null||track.uri()==null||!track.uri().matches("spotify:track:[A-Za-z0-9]{22}")||
            track.title()==null||track.artist()==null||track.title().length()>512||track.artist().length()>512||
            track.durationMs()<1000||track.durationMs()>MAX_DURATION)throw new RoomAudioPlayback.Unavailable("Faixa indisponível");
        long start=Math.max(0,Math.min(track.durationMs(),position));
        return URI.create(endpoint.toASCIIString()+"?uri="+encode(track.uri())+"&title="+encode(track.title())+
            "&artist="+encode(track.artist())+"&durationMs="+track.durationMs()+"&startMs="+start);
    }
    @Override public Stream open(Track track,long position)throws IOException{
        URI url=request(track,position);
        HttpURLConnection h=(HttpURLConnection)url.toURL().openConnection();
        h.setConnectTimeout(5000);h.setReadTimeout(4000);h.setInstanceFollowRedirects(false);
        h.setRequestProperty("Accept","audio/mpeg");h.setRequestProperty("Accept-Encoding","identity");
        h.setRequestProperty("User-Agent","Spotify-Mod-Room-Audio/1");
        boolean keep=false;
        try{
            int code=h.getResponseCode();
            if(code==401||code==403||code==404||code==410||code==451||code>=300&&code<400)
                throw new RoomAudioPlayback.Unavailable("Fonte ou faixa indisponível");
            if(code!=200)throw new IOException("Falha na fonte de áudio");
            long size=h.getContentLengthLong();
            if(size==0||size>MAX_BYTES)throw new RoomAudioPlayback.Unavailable("Tamanho de áudio inválido");
            String type=h.getContentType();
            if(type==null||!type.split(";",2)[0].strip().toLowerCase(Locale.ROOT).equals("audio/mpeg"))
                throw new RoomAudioPlayback.Unavailable("Formato de áudio inválido");
            if(!track.uri().equals(h.getHeaderField("X-Room-Track-Uri")))throw new RoomAudioPlayback.Unavailable("Faixa diferente");
            long duration=header(h,"X-Room-Duration-Ms"),start=header(h,"X-Room-Start-Ms");
            if(duration<1000||duration>MAX_DURATION||Math.abs(duration-track.durationMs())>Math.min(2000,Math.max(500,track.durationMs()/100))||
                start<0||start>Math.max(0,Math.min(track.durationMs(),position))||start>=duration)
                throw new RoomAudioPlayback.Unavailable("Duração ou posição incompatível");
            InputStream raw=h.getInputStream();
            InputStream bounded=new FilterInputStream(raw){
                long bytes;boolean closed;
                private void add(long n)throws IOException{if(n>0&&(bytes+=n)>MAX_BYTES)throw new RoomAudioPlayback.Unavailable("Limite de áudio");}
                @Override public int read()throws IOException{int v=super.read();if(v>=0)add(1);return v;}
                @Override public int read(byte[] b,int o,int n)throws IOException{int v=super.read(b,o,n);add(v);return v;}
                @Override public long skip(long n)throws IOException{long v=super.skip(n);add(v);return v;}
                @Override public synchronized void close()throws IOException{if(closed)return;closed=true;try{raw.close();}finally{h.disconnect();}}
            };
            keep=true;return new Stream(bounded,start);
        }finally{if(!keep)h.disconnect();}
    }
    private static long header(HttpURLConnection h,String name)throws IOException{
        try{return Long.parseLong(h.getHeaderField(name));}
        catch(NumberFormatException e){throw new RoomAudioPlayback.Unavailable("Metadados de áudio ausentes");}
    }
}
