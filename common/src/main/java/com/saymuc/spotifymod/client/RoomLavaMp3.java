package com.saymuc.spotifymod.client;

import com.sedmelluq.discord.lavaplayer.natives.mp3.Mp3Decoder;
import java.io.*;
import java.nio.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** LavaPlayer's incremental native MP3 codec, without its network source managers, HTTP
 * stack, Opus encoder, or independent player threads. The room owns timing and output. */
final class RoomLavaMp3 {
    private RoomLavaMp3(){}
    static RoomAudioPlayback.Decoder decode(InputStream media)throws IOException{
        BufferedInputStream input=new BufferedInputStream(media,32*1024);
        try{
            RoomMp3.skipTag(input);
            return new Decoder(input);
        }catch(IOException|RuntimeException|LinkageError e){
            try{input.close();}catch(IOException close){e.addSuppressed(close);}
            if(e instanceof IOException io)throw io;
            throw new IOException("LavaPlayer decoder unavailable",e);
        }
    }
    private static final class Decoder implements RoomAudioPlayback.Decoder {
        private final BufferedInputStream input;
        private final Mp3Decoder codec;
        private final byte[] compressed=new byte[Mp3Decoder.getMaximumFrameSize()];
        private final ByteBuffer direct=ByteBuffer.allocateDirect(compressed.length);
        private final ShortBuffer decoded=ByteBuffer.allocateDirect(4608*2).order(ByteOrder.nativeOrder()).asShortBuffer();
        private final short[] samples=new short[4608];
        private final AtomicBoolean closed=new AtomicBoolean();
        private int rate,channels;
        Decoder(BufferedInputStream input){this.input=input;codec=new Mp3Decoder();}
        private boolean valid(){return Mp3Decoder.hasFrameSync(compressed,0)&&!Mp3Decoder.isUnsupportedVersion(compressed,0)&&Mp3Decoder.isValidFrame(compressed,0);}
        private int readBytes(int offset,int length)throws IOException{
            int read=0;
            while(read<length){int n=input.read(compressed,offset+read,length-read);if(n<0)break;if(n>0)read+=n;}
            return read;
        }
        private boolean readFrame()throws IOException{
            int n=readBytes(0,4);
            if(n==0)return false;
            if(n!=4)throw new EOFException("Truncated MP3 header");
            int scanned=0;
            while(!valid()){
                if(++scanned>4096)throw new IOException("MP3 sync not found");
                int next=input.read();if(next<0)return false;
                System.arraycopy(compressed,1,compressed,0,3);compressed[3]=(byte)next;
            }
            int length=Mp3Decoder.getFrameSize(compressed,0);
            if(length<4||length>compressed.length)throw new IOException("Invalid MP3 frame size");
            if(readBytes(4,length-4)!=length-4)throw new EOFException("Truncated MP3 frame");
            int r=Mp3Decoder.getFrameSampleRate(compressed,0),c=Mp3Decoder.getFrameChannelCount(compressed,0);
            if(rate==0){rate=r;channels=c;}
            if(rate!=r||channels!=c)throw new IOException("MP3 format changed");
            direct.clear();direct.put(compressed,0,length);direct.flip();return true;
        }
        public RoomAudioPlayback.Frame next()throws IOException{
            while(!closed.get()&&readFrame()){
                // Cancellation may close the input during a network stall; never free the JNI
                // handle concurrently with native decode. No I/O occurs under this monitor.
                synchronized(codec){
                    if(closed.get())return null;
                    decoded.clear();
                    // mpg123 feed mode returns NEED_MORE when its output buffer is not full;
                    // LavaPlayer maps that status to zero. Match its own frame provider: limit
                    // output to one MP3 frame, otherwise valid partial PCM may be discarded.
                    decoded.limit((int)Mp3Decoder.getSamplesPerFrame(compressed,0)*channels);
                    int count;
                    try{count=codec.decode(direct,decoded);}catch(RuntimeException|LinkageError e){throw new IOException("LavaPlayer decode failed",e);}
                    if(count==0)continue;
                    if(count<0||count>samples.length||count%channels!=0||decoded.remaining()!=count)throw new IOException("Invalid PCM frame");
                    decoded.get(samples,0,count);
                    return new RoomAudioPlayback.Frame(samples,count,rate,channels);
                }
            }
            return null;
        }
        public void close(){
            if(!closed.compareAndSet(false,true))return;
            try{input.close();}catch(IOException ignored){}
            synchronized(codec){codec.close();}
        }
    }
}
