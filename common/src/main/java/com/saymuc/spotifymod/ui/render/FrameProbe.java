package com.saymuc.spotifymod.ui.render;

import java.util.Arrays;
import java.util.Locale;

/** Optional bounded render-thread submission timer for fixtures; no global profiler or IO. */
public final class FrameProbe {
    private final long[] samples=new long[2048];
    private int size,next;
    public void record(long elapsedNanos){
        if(elapsedNanos<0)return;
        samples[next]=elapsedNanos;next=(next+1)%samples.length;
        size=Math.min(samples.length,size+1);
    }
    public int count(){return size;}
    public long percentile(double percent){
        if(size==0)return 0;
        long[] sorted=Arrays.copyOf(samples,size);Arrays.sort(sorted);
        int index=Math.max(0,Math.min(size-1,(int)Math.ceil(percent*size)-1));
        return sorted[index];
    }
    public String summary(String label){
        return String.format(Locale.ROOT,"SUI render submission: %s, frames=%d, p50=%.3fms, p95=%.3fms (not FPS/GPU)",label,size,percentile(.50)/1e6,percentile(.95)/1e6);
    }
}
