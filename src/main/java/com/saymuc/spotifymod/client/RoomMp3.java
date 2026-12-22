package com.saymuc.spotifymod.client;

import javazoom.jl.decoder.*;
import javax.sound.sampled.*;
import java.io.*;

/** Incremental MP3 decoding and bounded JavaSound PCM output on Windows/Linux. */
final class RoomMp3 {
    private RoomMp3(){}
    static RoomAudioPlayback playback(RoomAudioEndpoint endpoint){return new RoomAudioPlayback((target,pos)->open(endpoint,target,pos),RoomMp3::output);}
    static RoomAudioPlayback.Opened open(RoomAudioEndpoint endpoint,RoomAudioPlayback.Target target,long pos)throws IOException{
        var stream=endpoint.open(target.track(),pos);
        try{return new RoomAudioPlayback.Opened(decode(stream.input()),stream.startMs());}
        catch(IOException|RuntimeException e){try{stream.close();}catch(IOException close){e.addSuppressed(close);}throw e;}
    }
    static RoomAudioPlayback.Decoder decode(InputStream stream)throws IOException{
        BufferedInputStream input=new BufferedInputStream(stream,32*1024);
        try{
            skipTag(input);
            Bitstream bits=new Bitstream(input);
            // librespot already bundles the GDX JLayer fork. Use its own MP3Decoder /
            // OutputBuffer API rather than adding conflicting upstream javazoom classes.
            MP3Decoder decoder=new MP3Decoder();
            return new RoomAudioPlayback.Decoder(){
                OutputBuffer buffer;
                int channels,rate;
                final short[] pcm=new short[4608];
                final java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
                public RoomAudioPlayback.Frame next()throws Exception{
                    Header header=bits.readFrame();if(header==null)return null;
                    try{
                        int c=header.mode()==Header.SINGLE_CHANNEL?1:2,r=header.getSampleRate();
                        if(buffer==null){
                            channels=c;rate=r;buffer=new OutputBuffer(channels,false);
                            buffer.setReplayGainScale(1f);decoder.setOutputBuffer(buffer);
                        }
                        if(c!=channels||r!=rate)throw new IOException("Formato MP3 alterado");
                        decoder.decodeFrame(header,bits);
                        int bytes=buffer.reset();byte[] raw=buffer.getBuffer();
                        if(bytes<=0||bytes%2!=0||bytes>pcm.length*2||bytes>raw.length)throw new IOException("Frame PCM inválido");
                        for(int i=0;i<bytes/2;i++)pcm[i]=(short)((raw[i*2]&255)|(raw[i*2+1]<<8));
                        return new RoomAudioPlayback.Frame(pcm,bytes/2,rate,channels);
                    }finally{bits.closeFrame();}
                }
                public void close(){if(closed.compareAndSet(false,true))try{input.close();}catch(IOException ignored){}}
            };
        }catch(IOException|RuntimeException e){input.close();throw e;}
    }
    /** Prevent oversized ID3 tag allocation by the decoder; metadata is already in the room. */
    static void skipTag(BufferedInputStream input)throws IOException{
        input.mark(10);
        byte[] header=input.readNBytes(10);
        if(header.length<3||header[0]!='I'||header[1]!='D'||header[2]!='3'){input.reset();return;}
        if(header.length!=10)throw new IOException("ID3 truncado");
        int length=0;
        for(int i=6;i<10;i++){
            if((header[i]&128)!=0)throw new IOException("ID3 inválido");
            length=(length<<7)|(header[i]&127);
        }
        if(length>1024*1024)throw new IOException("ID3 muito grande");
        input.skipNBytes(length+(header[3]==4&&(header[5]&16)!=0?10:0));
    }
    static RoomAudioPlayback.Output output(RoomAudioPlayback.Frame f)throws LineUnavailableException{
        var format=new AudioFormat(f.rate(),16,f.channels(),true,false);
        SourceDataLine line=AudioSystem.getSourceDataLine(format);
        try{line.open(format,Math.max(4096,f.rate()*f.channels()*2/8));}
        catch(LineUnavailableException|RuntimeException e){line.close();throw e;}
        return new RoomAudioPlayback.Output(){
            final byte[] pcm=new byte[9216];boolean paused=true;
            final java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
            public void write(RoomAudioPlayback.Frame frame,int volume){
                if(frame.rate()!=f.rate()||frame.channels()!=f.channels())throw new IllegalArgumentException("Formato de áudio alterado");
                int bytes=frame.count()*2;
                for(int i=0;i<frame.count();i++){int s=frame.samples()[i]*volume/100;pcm[i*2]=(byte)s;pcm[i*2+1]=(byte)(s>>8);}
                if(line.write(pcm,0,bytes)!=bytes)throw new IllegalStateException("Saída de áudio interrompida");
            }
            public long queuedMs(){return Math.max(0,line.getBufferSize()-line.available())*1000L/(f.rate()*f.channels()*2);}
            public void pause(boolean value){if(value!=paused){paused=value;if(value)line.stop();else line.start();}}
            public void flush(){line.flush();}
            public void close(){if(closed.compareAndSet(false,true))try{line.stop();line.flush();}finally{line.close();}}
        };
    }
}
