package com.saymuc.spotifymod.client;

import com.google.gson.*;
import com.saymuc.spotifymod.party.RoomProtocol;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Public read-only Audius REST endpoints. No Spotify URLs, credentials, downloads or gated access. */
final class AudiusApi {
    private static final String BASE="https://api.audius.co/v1";
    private static final int MAX_JSON=512*1024, MAX_RESULTS=25;
    static final long MAX_STREAM=160L*1024*1024;
    static URI searchUri(String query){
        return URI.create(BASE+"/tracks/search?limit="+MAX_RESULTS+"&query="+URLEncoder.encode(query.strip(),StandardCharsets.UTF_8));
    }
    static URI streamUri(String uri){
        if(!RoomProtocol.uriMatches(RoomProtocol.Source.AUDIUS,uri))throw new IllegalArgumentException("Faixa Audius inválida");
        return URI.create(BASE+"/tracks/"+uri.substring("audius:track:".length())+"/stream");
    }
    static List<SearchItem> search(String query)throws IOException {
        if(query==null||query.isBlank()||query.length()>200)return List.of();
        try(InputStream in=open(searchUri(query),false,MAX_JSON)){
            byte[] data=in.readAllBytes();
            return parse(new String(data,StandardCharsets.UTF_8));
        }
    }
    static List<SearchItem> parse(String json)throws IOException{
        try{
            JsonElement data=JsonParser.parseString(json).getAsJsonObject().get("data");
            if(data==null||!data.isJsonArray())throw new IOException("Resposta Audius inválida");
            List<SearchItem> result=new ArrayList<>();Set<String> seen=new HashSet<>();
            for(JsonElement entry:data.getAsJsonArray()){
                if(result.size()>=MAX_RESULTS)break;
                try{
                    JsonObject t=entry.getAsJsonObject();
                    if(flag(t,"is_stream_gated")||flag(t,"is_unlisted")||flag(t,"is_delete")||flag(t,"is_deleted")||
                        (t.has("is_available")&&!flag(t,"is_available"))||
                        (t.has("is_streamable")&&!flag(t,"is_streamable")))continue;
                    JsonElement conditions=t.get("stream_conditions");
                    if(conditions!=null&&!conditions.isJsonNull()&&(!conditions.isJsonObject()||!conditions.getAsJsonObject().isEmpty()))continue;
                    if(t.has("access")&&t.get("access").isJsonObject()){
                        JsonObject access=t.getAsJsonObject("access");
                        if(access.has("stream")&&!flag(access,"stream"))continue;
                    }
                    String id=t.get("id").getAsString(),uri="audius:track:"+id;
                    long seconds=t.get("duration").getAsLong();
                    if(!RoomProtocol.uriMatches(RoomProtocol.Source.AUDIUS,uri)||seconds<1||seconds>3600)continue;
                    String title=clean(t.get("title").getAsString());
                    String artist=clean(t.getAsJsonObject("user").get("name").getAsString());
                    if(!title.isBlank()&&!artist.isBlank()&&seen.add(uri))result.add(new SearchItem(uri,title,artist,"",seconds*1000));
                }catch(RuntimeException ignored){/* Ignore malformed tracks, not the entire result. */}
            }
            return List.copyOf(result);
        }catch(RuntimeException e){throw new IOException("Resposta Audius inválida",e);}
    }
    private static boolean flag(JsonObject t,String k){return t.has(k)&&!t.get(k).isJsonNull()&&t.get(k).getAsBoolean();}
    private static String clean(String str){return str.codePoints().filter(c->!Character.isISOControl(c)&&c!=167&&Character.getType(c)!=Character.FORMAT)
        .limit(120).collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString().strip();}
    static InputStream stream(String uri)throws IOException{return open(streamUri(uri),true,MAX_STREAM);}
    /** Only the official endpoint may choose a public HTTPS CDN redirect, never a room participant. */
    static void validateEndpoint(URI uri)throws IOException{
        if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null||
            (uri.getPort()!=-1&&uri.getPort()!=443))throw new IOException("Destino Audius inválido");
        for(InetAddress address:InetAddress.getAllByName(uri.getHost())){
            byte[] b=address.getAddress();
            if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||
                address.isMulticastAddress()||(b.length==16&&(b[0]&0xfe)==0xfc)||(b.length==4&&(b[0]&255)==100&&(b[1]&0xc0)==64))
                throw new IOException("Destino de áudio privado");
        }
    }
    private static InputStream open(URI uri,boolean audio,long max)throws IOException{
        for(int redirects=0;redirects<=4;redirects++){
            validateEndpoint(uri);
            HttpURLConnection h=(HttpURLConnection)uri.toURL().openConnection();
            h.setConnectTimeout(5000);h.setReadTimeout(5000);h.setInstanceFollowRedirects(false);
            h.setRequestProperty("Accept",audio?"audio/mpeg, application/octet-stream":"application/json");
            h.setRequestProperty("User-Agent","Spotify-Mod-Audius-Rooms/1");
            boolean keep=false;
            try{
                int code=h.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    if(!audio)throw new IOException("Redirecionamento inesperado na busca");
                    String location=h.getHeaderField("Location");if(location==null)throw new IOException("Redirecionamento inválido");
                    uri=uri.resolve(location);continue;
                }
                if(code==401||code==403||code==404||code==451)throw new AudiusPlayback.Unavailable("Faixa indisponível ou restrita");
                if(code!=200)throw new IOException("Audius HTTP "+code);
                long length=h.getContentLengthLong();if(length>max)throw new IOException("Resposta Audius muito grande");
                String type=h.getContentType();
                if(audio&&type!=null&&!type.toLowerCase(Locale.ROOT).startsWith("audio/")&&!type.toLowerCase(Locale.ROOT).startsWith("application/octet-stream"))
                    throw new IOException("Resposta não é áudio");
                InputStream input=h.getInputStream();keep=true;
                return new FilterInputStream(input){
                    long bytes;
                    private void count(long n)throws IOException{if(n>0&&(bytes+=n)>max)throw new IOException("Limite de stream");}
                    @Override public int read()throws IOException{int v=super.read();if(v>=0)count(1);return v;}
                    @Override public int read(byte[] b,int o,int n)throws IOException{int v=super.read(b,o,n);count(v);return v;}
                    @Override public void close() throws IOException{try{super.close();}finally{h.disconnect();}}
                };
            }finally{if(!keep)h.disconnect();}
        }
        throw new IOException("Muitos redirecionamentos");
    }
}
