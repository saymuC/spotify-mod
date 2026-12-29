package com.saymuc.spotifymod.client;

import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.*;

/** Streaming adapter for yt-dlp: an explicit rights-cleared catalogue URL, or an unrestricted
 * title/artist search so a listener without Spotify Premium hears the room's own track.
 * No shell, cookies, plugins, playlists, downloaded media files or track-sized buffers. */
final class RoomYtDlp {
    private static final long MAX_BYTES=160L*1024*1024;
    interface Launcher { Process start(List<String> arguments)throws IOException; }
    private final Launcher launcher;
    RoomYtDlp(Launcher launcher){this.launcher=launcher;}
    static RoomYtDlp system(){return new RoomYtDlp(RoomYtDlp::launchProcess);}
    /** Starts the bundled extractor with stderr drained on a daemon thread. The field
     * ProcessBuilder.Redirect.DISCARD exists only since Java 9 and JvmDowngrader does not
     * back-port it, so using it throws NoSuchFieldError on the Java 8 Forge runtime and the
     * extractor never starts. Draining the pipe also keeps a full buffer from blocking it. */
    static Process launchProcess(List<String> arguments)throws IOException{
        List<String> command=new ArrayList<>(arguments);command.set(0,RoomYtDlpBinary.command());
        Process process=new ProcessBuilder(command).start();
        Thread drain=new Thread(()->{
            try(InputStream error=process.getErrorStream()){byte[] buffer=new byte[4096];while(error.read(buffer)>=0);}
            catch(IOException ignored){}
        },"room-yt-dlp-stderr");drain.setDaemon(true);drain.start();
        return process;
    }
    static List<String> arguments(URI approved){
        return arguments(approved.toASCIIString());
    }
    /** Title/artist search. The query is one positional argument after "--", so peer metadata
     * can never turn into a yt-dlp option or a second target. */
    static List<String> searchArguments(String query){
        return arguments("ytsearch1:"+query);
    }
    private static List<String> arguments(String target){
        // Select a single supported audio/container stream; never invoke a postprocessor.
        // Prefer HLS audio: it arrives as fragments, so a transient fragment failure is retried
        // in place (--fragment-retries) instead of ending the whole extraction, and its URLs hit
        // YouTube's intermittent media 403 far less than the DASH/web-stream URLs do. The plain
        // container formats stay as fallback. Whole-download retries stay at 0: yt-dlp does not
        // retry a 403 anyway, and a retry over stdout (--output -) can duplicate bytes.
        return List.of("yt-dlp","--ignore-config","--no-plugin-dirs","--no-cache-dir","--no-playlist","--no-progress",
            "--socket-timeout","5","--retries","0","--fragment-retries","3","--format",
            "bestaudio[protocol^=m3u8]/bestaudio[ext~='^(mp3|m4a|webm|ogg|oga|opus|wav|flac|aac)$']/best[ext~='^(mp3|m4a|webm|ogg|oga|opus|wav|flac|aac)$']",
            "--output","-","--",target);
    }
    RoomAudioSource.Media open(URI approved)throws IOException{
        return open(approved,-1);
    }
    RoomAudioSource.Media open(URI approved,long expectedSize)throws IOException{
        return launch(arguments(approved),expectedSize);
    }
    RoomAudioSource.Media openSearch(String query)throws IOException{
        return launch(searchArguments(query),-1);
    }
    private RoomAudioSource.Media launch(List<String> arguments,long expectedSize)throws IOException{
        if(expectedSize==0||expectedSize>MAX_BYTES||expectedSize< -1)throw new IOException("Tamanho de áudio inválido");
        Process process;
        try{process=launcher.start(arguments);}
        catch(IOException e){throw new RoomAudioPlayback.Unavailable("Extrator indisponível");}
        try{process.getOutputStream().close();}catch(IOException e){process.destroyForcibly();throw e;}
        return new Stream(process,expectedSize);
    }
    private static final class Stream implements RoomAudioSource.Media {
        private final Process process;
        private final AtomicBoolean closed=new AtomicBoolean();
        private final AtomicLong readSince=new AtomicLong();
        private final AtomicBoolean timedOut=new AtomicBoolean();
        private final InputStream input;
        private final Thread watchdog;
        Stream(Process process,long expectedSize){
            this.process=process;
            this.input=new FilterInputStream(process.getInputStream()){
                long count;
                private int finish(int n)throws IOException{
                    if(n>0&&(count+=n)>(expectedSize<0?MAX_BYTES:expectedSize)){Stream.this.close();throw new IOException("Limite de áudio");}
                    if(n<0&&!closed.get()){
                        if(timedOut.get())throw new IOException("Tempo de extração esgotado");
                        try{if(!process.waitFor(2,TimeUnit.SECONDS)){Stream.this.close();throw new IOException("Extrator não encerrou");}}
                        catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
                        // A non-zero exit (e.g. YouTube's intermittent HTTP 403) is transient:
                        // throw a retryable IOException so the playback policy reopens a fresh process.
                        if(process.exitValue()!=0)throw new IOException("Extração interrompida");
                        if(expectedSize>=0&&count!=expectedSize)throw new IOException("Gravação autorizada incompleta");
                    }
                    return n;
                }
                @Override public int read()throws IOException{
                    readSince.set(System.nanoTime());try{int n=in.read();finish(n<0?-1:1);return n;}finally{readSince.set(0);}
                }
                @Override public int read(byte[] data,int offset,int length)throws IOException{
                    readSince.set(System.nanoTime());try{return finish(in.read(data,offset,length));}finally{readSince.set(0);}
                }
                @Override public long skip(long n)throws IOException{
                    byte[] scratch=new byte[(int)Math.min(8192,Math.max(0,n))];long skipped=0;
                    while(skipped<n){int r=read(scratch,0,(int)Math.min(scratch.length,n-skipped));if(r<0)break;skipped+=r;}return skipped;
                }
                @Override public void close()throws IOException{Stream.this.close();}
            };
            watchdog=new Thread(()->{
                try{while(!closed.get()&&process.isAlive()){
                    Thread.sleep(250);long start=readSince.get();
                    if(start!=0&&System.nanoTime()-start>TimeUnit.SECONDS.toNanos(12)){
                        timedOut.set(true);process.destroyForcibly();return;
                    }
                }}catch(InterruptedException ignored){Thread.currentThread().interrupt();}
            },"room-yt-dlp-watchdog");watchdog.setDaemon(true);watchdog.start();
        }
        public InputStream input(){return input;}
        public long startMs(){return 0;}
        public boolean requiresContainerDecoder(){return true;}
        public void close()throws IOException{
            if(closed.compareAndSet(false,true)){
                process.destroyForcibly();watchdog.interrupt();process.getInputStream().close();process.getErrorStream().close();
            }
        }
    }
}
