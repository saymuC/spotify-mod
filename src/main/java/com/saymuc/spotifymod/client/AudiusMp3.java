package com.saymuc.spotifymod.client;

import javazoom.jl.decoder.*;
import javax.sound.sampled.*;
import java.io.*;

/** Incremental MP3 decoding and bounded JavaSound PCM output on Windows/Linux. */
final class AudiusMp3 {
    private AudiusMp3(){}
    static AudiusPlayback playback(){return new AudiusPlayback(AudiusMp3::open,AudiusMp3::output);}
    static AudiusPlayback.Decoder open(String uri)throws IOException{return decode(AudiusApi.stream(uri));}
    static AudiusPlayback.Decoder decode(InputStream stream){
        Bitstream bits=new Bitstream(new BufferedInputStream(stream,32*1024));
        Decoder decoder=new Decoder();
        return new AudiusPlayback.Decoder(){
            public AudiusPlayback.Frame next()throws Exception{
                Header header=bits.readFrame();if(header==null)return null;
                try{
                    SampleBuffer b=(SampleBuffer)decoder.decodeFrame(header,bits);
                    return new AudiusPlayback.Frame(b.getBuffer(),b.getBufferLength(),b.getSampleFrequency(),b.getChannelCount());
                }finally{bits.closeFrame();}
            }
            public void close(){try{bits.close();}catch(BitstreamException ignored){}}
        };
    }
    static AudiusPlayback.Output output(AudiusPlayback.Frame f)throws LineUnavailableException{
        var format=new AudioFormat(f.rate(),16,f.channels(),true,false);
        SourceDataLine line=AudioSystem.getSourceDataLine(format);
        try{line.open(format,Math.max(4096,f.rate()*f.channels()*2/8));}
        catch(LineUnavailableException|RuntimeException e){line.close();throw e;}
        return new AudiusPlayback.Output(){
            final byte[] pcm=new byte[9216];boolean paused=true;
            public void write(AudiusPlayback.Frame frame,int volume){
                if(frame.rate()!=f.rate()||frame.channels()!=f.channels())throw new IllegalArgumentException("Formato de áudio alterado");
                int bytes=frame.count()*2;
                for(int i=0;i<frame.count();i++){int s=frame.samples()[i]*volume/100;pcm[i*2]=(byte)s;pcm[i*2+1]=(byte)(s>>8);}
                if(line.write(pcm,0,bytes)!=bytes)throw new IllegalStateException("Saída de áudio interrompida");
            }
            public long queuedMs(){return Math.max(0,line.getBufferSize()-line.available())*1000L/(f.rate()*f.channels()*2);}
            public void pause(boolean value){if(value!=paused){paused=value;if(value)line.stop();else line.start();}}
            public void flush(){line.flush();}
            public void close(){try{line.stop();line.flush();}finally{line.close();}}
        };
    }
}
