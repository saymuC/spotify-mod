package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.party.RoomProtocol.Track;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Exact, locally trusted recording catalogue. Room messages cannot supply paths or URLs. */
final class RoomAuthorizedCatalog implements RoomAudioSource {
    private static final int MAX_CATALOG_BYTES=1024*1024, MAX_ENTRIES=4096;
    private static final long MAX_MEDIA=160L*1024*1024;
    private record Entry(long duration,String location){}
    private final Path root;
    private final Map<String,Entry> entries;
    private final RoomYtDlp extractor;
    private RoomAuthorizedCatalog(Path root,Map<String,Entry> entries,RoomYtDlp extractor){
        this.root=root;this.entries=Map.copyOf(entries);this.extractor=extractor;
    }
    static RoomAuthorizedCatalog load(Path dir){
        Path catalogue=dir.resolve("authorized-room-tracks.tsv");
        try(InputStream input=Files.isRegularFile(catalogue)?Files.newInputStream(catalogue):
                RoomAuthorizedCatalog.class.getResourceAsStream("/spotify-room-authorized-tracks.tsv")){
            if(input!=null)return parse(dir,input,RoomYtDlp.system());
        }catch(IOException|RuntimeException ignored){}
        return new RoomAuthorizedCatalog(dir,Map.of(),RoomYtDlp.system());
    }
    static RoomAuthorizedCatalog parse(Path root,InputStream input,RoomYtDlp extractor)throws IOException{
        byte[] raw=input.readNBytes(MAX_CATALOG_BYTES+1);
        if(raw.length>MAX_CATALOG_BYTES)throw new IOException("Catálogo muito grande");
        Map<String,Entry> entries=new HashMap<>();
        try(BufferedReader lines=new BufferedReader(new StringReader(new String(raw,StandardCharsets.UTF_8)))){
            String line;
            while((line=lines.readLine())!=null){
                if(line.isBlank()||line.startsWith("#"))continue;
                String[] fields=line.split("\\t",-1);
                if(fields.length!=3||!SpotifyUri.isCanonicalTrack(fields[0])||fields[2].length()>2048||entries.size()>=MAX_ENTRIES)
                    throw new IOException("Entrada inválida no catálogo");
                try{
                    long duration=Long.parseLong(fields[1]);String location=fields[2];
                    if(duration<1000||duration>3_600_000||!validLocation(location)||entries.putIfAbsent(fields[0],new Entry(duration,location))!=null)
                        throw new IOException("Entrada inválida no catálogo");
                }catch(IllegalArgumentException e){throw new IOException("Entrada inválida no catálogo",e);}
            }
        }
        return new RoomAuthorizedCatalog(root,entries,extractor);
    }
    private static boolean validLocation(String value){
        if(value.startsWith("file:")){
            Path name=Path.of(value.substring(5));
            return !name.isAbsolute()&&name.getNameCount()==1&&!value.contains("\\")&&value.toLowerCase(Locale.ROOT).endsWith(".mp3");
        }
        URI uri=URI.create(value);
        return "https".equals(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null&&uri.getFragment()==null&&uri.getPort()==-1;
    }
    @Override public boolean configured(){return !entries.isEmpty();}
    @Override public Media open(Track track,long position)throws IOException{
        Entry entry=track==null?null:entries.get(track.uri());
        if(entry==null||position<0||position>=track.durationMs()||Math.abs(entry.duration-track.durationMs())>Math.min(2000,Math.max(500,track.durationMs()/100)))
            throw new RoomAudioPlayback.Unavailable("Faixa sem gravação autorizada");
        if(!entry.location.startsWith("file:"))return extractor.open(URI.create(entry.location));
        Path base;
        try{base=root.resolve("room-media").toRealPath();}catch(IOException e){throw new RoomAudioPlayback.Unavailable("Biblioteca local indisponível");}
        Path file;
        try{file=base.resolve(entry.location.substring(5)).toRealPath();}catch(IOException e){throw new RoomAudioPlayback.Unavailable("Gravação local indisponível");}
        if(!file.startsWith(base)||!Files.isRegularFile(file)||Files.size(file)<=0||Files.size(file)>MAX_MEDIA)
            throw new RoomAudioPlayback.Unavailable("Gravação local inválida");
        InputStream bytes=Files.newInputStream(file);
        return new Media(){
            public InputStream input(){return bytes;}
            public long startMs(){return 0;}
            public void close()throws IOException{bytes.close();}
        };
    }
}
