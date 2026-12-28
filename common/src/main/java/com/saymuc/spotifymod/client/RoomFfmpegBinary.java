package com.saymuc.spotifymod.client;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.Locale;

/** Materializes the decoder shipped inside the mod, only on first use.
 * No player-facing install, PATH changes or runtime download. */
final class RoomFfmpegBinary {
    private static final String ROOT="/spotify-room-native/ffmpeg/";
    // Integrity is enforced by the bundled SHA-256; this bound only caps extraction size.
    private static final int MAX_BYTES=64*1024*1024;
    private static String executable;
    private RoomFfmpegBinary(){}
    static String platform(String os,String arch){
        String a=arch.toLowerCase(Locale.ROOT), o=os.toLowerCase(Locale.ROOT);
        if(!a.equals("amd64")&&!a.equals("x86_64"))return "";
        if(o.startsWith("windows"))return "windows-x86_64";
        if(o.startsWith("linux"))return "linux-x86_64";
        return "";
    }
    static synchronized String command()throws IOException{
        if(executable!=null)return executable;
        String platform=platform(System.getProperty("os.name",""),System.getProperty("os.arch",""));
        // Unbundled developer builds or unsupported platforms retain the former optional system fallback.
        if(platform.isEmpty())return "ffmpeg";
        String name=platform.startsWith("windows")?"ffmpeg.exe":"ffmpeg";
        String resource=ROOT+platform+"/"+name;
        try(InputStream binary=RoomFfmpegBinary.class.getResourceAsStream(resource)){
            if(binary==null)return "ffmpeg";
            byte[] expected;
            try(InputStream checksum=RoomFfmpegBinary.class.getResourceAsStream(resource+".sha256")){
                if(checksum==null)throw new IOException("Missing bundled decoder checksum");
                expected=new byte[32];
                for(int i=0;i<expected.length;i++){
                    int hi=Character.digit(checksum.read(),16),lo=Character.digit(checksum.read(),16);
                    if(hi<0||lo<0)throw new IOException("Invalid bundled decoder checksum");
                    expected[i]=(byte)((hi<<4)|lo);
                }
                int end=checksum.read();
                if(end!=-1&&(end!='\n'||checksum.read()!=-1))throw new IOException("Invalid bundled decoder checksum");
            }
            Path dir=Files.createTempDirectory("spotify-room-decoder-");
            Path file=dir.resolve(name);
            try{
                extract(binary,file,expected);
                if(!platform.startsWith("windows")&&!file.toFile().setExecutable(true,true))
                    throw new IOException("Cannot enable bundled decoder");
                // Reverse JVM shutdown order removes the file before its private folder.
                dir.toFile().deleteOnExit();file.toFile().deleteOnExit();
                executable=file.toAbsolutePath().toString();
                return executable;
            }catch(IOException|RuntimeException e){
                try{Files.deleteIfExists(file);}catch(IOException ignored){}
                try{Files.deleteIfExists(dir);}catch(IOException ignored){}
                throw e;
            }
        }
    }
    static void extract(InputStream binary,Path output,byte[] expected)throws IOException{
        extract(binary,output,expected,MAX_BYTES);
    }
    static void extract(InputStream binary,Path output,byte[] expected,int maximum)throws IOException{
        final MessageDigest digest;
        try{digest=MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException e){throw new IOException("SHA-256 unavailable",e);}
        try(OutputStream out=Files.newOutputStream(output,StandardOpenOption.CREATE_NEW)){
            byte[] buffer=new byte[16384];int n,total=0;
            while((n=binary.read(buffer))!=-1){
                if(n==0)continue;
                if(n>maximum-total)throw new IOException("Bundled decoder exceeds size limit");
                total+=n;digest.update(buffer,0,n);out.write(buffer,0,n);
            }
            if(total==0||!MessageDigest.isEqual(expected,digest.digest()))
                throw new IOException("Bundled decoder integrity check failed");
        }
    }
}

