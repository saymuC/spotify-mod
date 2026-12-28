package com.saymuc.spotifymod.client;

import java.io.*;
import java.nio.file.*;

/** Extracts the pinned, checksum-verified standalone executable once per JVM. */
final class RoomYtDlpBinary {
    private static final String ROOT="/spotify-room-native/yt-dlp/";
    private static final int MAX_BYTES=64*1024*1024;
    private static String executable;
    private RoomYtDlpBinary(){}
    static synchronized String command()throws IOException{
        if(executable!=null)return executable;
        String platform=RoomFfmpegBinary.platform(System.getProperty("os.name",""),System.getProperty("os.arch",""));
        String name=platform.startsWith("windows")?"yt-dlp.exe":"yt-dlp";
        // An unbundled developer build or unsupported platform uses a system yt-dlp on PATH,
        // matching the optional FFmpeg decoder fallback (launch() reports it unavailable if absent).
        if(platform.isEmpty())return name;
        String resource=ROOT+platform+"/"+name;
        try(InputStream binary=RoomYtDlpBinary.class.getResourceAsStream(resource)){
            if(binary==null)return name;
            byte[] expected=new byte[32];
            try(InputStream sha=RoomYtDlpBinary.class.getResourceAsStream(resource+".sha256")){
                if(sha==null)throw new IOException("Bundled extractor checksum missing");
                for(int i=0;i<expected.length;i++){
                    int hi=Character.digit(sha.read(),16),lo=Character.digit(sha.read(),16);
                    if(hi<0||lo<0)throw new IOException("Invalid extractor checksum");
                    expected[i]=(byte)((hi<<4)|lo);
                }
                int end=sha.read();if(end!=-1&&(end!='\n'||sha.read()!=-1))throw new IOException("Invalid extractor checksum");
            }
            Path dir=Files.createTempDirectory("spotify-room-extractor-");Path file=dir.resolve(name);
            try{
                RoomFfmpegBinary.extract(binary,file,expected,MAX_BYTES);
                if(!platform.startsWith("windows")&&!file.toFile().setExecutable(true,true))throw new IOException("Cannot enable extractor");
                dir.toFile().deleteOnExit();file.toFile().deleteOnExit();
                executable=file.toAbsolutePath().toString();return executable;
            }catch(IOException|RuntimeException e){
                try{Files.deleteIfExists(file);}catch(IOException ignored){}
                try{Files.deleteIfExists(dir);}catch(IOException ignored){}
                throw e;
            }
        }
    }
}
