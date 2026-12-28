package com.saymuc.spotifymod.client;

import java.io.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.*;

/** Optional local decoder for an already opened authorized audio stream. Never receives a URL,
 * pathname, metadata or user-controlled command argument. Uses a bundled local executable when available. */
final class RoomFfmpeg {
    private static final int RATE=44100, CHANNELS=2, SAMPLES=1764, MAX_INPUT=160*1024*1024;
    private RoomFfmpeg(){}
    static RoomAudioPlayback.Decoder decode(InputStream media)throws IOException{
        final Process process;
        try{
            process=new ProcessBuilder(RoomFfmpegBinary.command(),"-hide_banner","-loglevel","error","-nostdin",
                "-protocol_whitelist","pipe","-format_whitelist","mp3,mov,mp4,m4a,matroska,webm,ogg,wav,flac,aac",
                "-probesize","1048576","-analyzeduration","3000000","-threads","1","-i","pipe:0",
                "-map","0:a:0","-vn","-sn","-dn","-filter_threads","1","-ac",Integer.toString(CHANNELS),
                "-ar",Integer.toString(RATE),"-c:a","pcm_s16le","-f","s16le","pipe:1").start();
        }catch(IOException|RuntimeException e){try{media.close();}catch(IOException ignored){}throw e;}
        return new PipeDecoder(process,media);
    }
    private static final class PipeDecoder implements RoomAudioPlayback.Decoder {
        final Process process;
        final InputStream media,pcm;
        final AtomicBoolean closed=new AtomicBoolean();
        final AtomicBoolean parked=new AtomicBoolean();
        final AtomicReference<IOException> failed=new AtomicReference<>();
        final AtomicLong progress=new AtomicLong(System.nanoTime());
        final byte[] bytes=new byte[SAMPLES*2];
        final short[] samples=new short[SAMPLES];
        final Thread pump,errors,watchdog;
        PipeDecoder(Process process,InputStream media){
            this.process=process;this.media=media;pcm=process.getInputStream();
            pump=daemon("room-ffmpeg-input",()->{
                try(InputStream in=media;OutputStream out=process.getOutputStream()){
                    byte[] chunk=new byte[16*1024];long total=0;int n;
                    while(!closed.get()&&(n=in.read(chunk))!=-1){
                        if(n==0)continue;
                        if((total+=n)>MAX_INPUT)throw new IOException("Limite de áudio");
                        out.write(chunk,0,n);
                    }
                }catch(IOException e){if(!closed.get())failed.compareAndSet(null,e);}
            });
            errors=daemon("room-ffmpeg-stderr",()->{
                try(InputStream err=process.getErrorStream()){
                    byte[] discard=new byte[1024];while(!closed.get()&&err.read(discard)!=-1){}
                }catch(IOException ignored){}
            });
            watchdog=daemon("room-ffmpeg-watchdog",()->{
                try{
                    while(!closed.get()&&process.isAlive()){
                        Thread.sleep(500);
                        if(parked.get()){progress.set(System.nanoTime());continue;}
                        if(System.nanoTime()-progress.get()>TimeUnit.SECONDS.toNanos(10)){
                            failed.compareAndSet(null,new IOException("Tempo de decodificação esgotado"));
                            process.destroyForcibly();return;
                        }
                    }
                }catch(InterruptedException ignored){Thread.currentThread().interrupt();}
            });
            pump.start();errors.start();watchdog.start();
        }
        @Override public RoomAudioPlayback.Frame next()throws Exception{
            if(closed.get())return null;
            int count=0;
            while(count<bytes.length){
                int n=pcm.read(bytes,count,bytes.length-count);
                if(n<0)break;
                if(n>0){count+=n;progress.set(System.nanoTime());}
            }
            if(count==0){
                if(closed.get())return null;
                if(!process.waitFor(2,TimeUnit.SECONDS)){close();throw new IOException("FFmpeg não encerrou");}
                IOException failure=failed.get();
                if(failure!=null)throw failure;
                if(process.exitValue()!=0)throw new IOException("FFmpeg não conseguiu decodificar");
                return null;
            }
            if(count%(CHANNELS*2)!=0)throw new IOException("PCM incompleto");
            for(int i=0;i<count/2;i++)samples[i]=(short)((bytes[i*2]&255)|(bytes[i*2+1]<<8));
            return new RoomAudioPlayback.Frame(samples,count/2,RATE,CHANNELS);
        }
        @Override public void pause(boolean value){parked.set(value);}
        @Override public void close(){
            if(!closed.compareAndSet(false,true))return;
            process.destroyForcibly();
            try{media.close();}catch(IOException ignored){}
            try{pcm.close();}catch(IOException ignored){}
            try{process.getOutputStream().close();}catch(IOException ignored){}
            try{process.getErrorStream().close();}catch(IOException ignored){}
            pump.interrupt();errors.interrupt();watchdog.interrupt();
        }
    }
    private static Thread daemon(String name,Runnable run){Thread t=new Thread(run,name);t.setDaemon(true);return t;}
}

