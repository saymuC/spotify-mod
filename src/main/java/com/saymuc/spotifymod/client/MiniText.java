package com.saymuc.spotifymod.client;

import java.util.List;
import java.util.function.ToIntFunction;

/** Cached by render widgets; no permanently discarded words, even for boxes with only one row. */
final class MiniText {
    record Pages(List<String> rows,int rowsPerPage) {
        int count(){ return Math.max(1,(rows.size()+rowsPerPage-1)/rowsPerPage); }
        List<String> page(long elapsedMs,long durationMs) {
            int count=count();
            int index=durationMs>0?(int)Math.min(count-1,Math.max(0,elapsedMs)*(double)count/durationMs)
                    :(int)(Math.max(0,elapsedMs)/1800%count);
            int first=Math.min(rows.size(),index*rowsPerPage);
            return rows.subList(first,Math.min(rows.size(),first+rowsPerPage));
        }
    }
    static Pages prepare(String text,int width,int height,int rowHeight,ToIntFunction<String> measure) {
        return new Pages(List.copyOf(TextWrap.wrap(text,Math.max(1,width),measure)),Math.max(1,height/Math.max(1,rowHeight)));
    }
    static String time(long ms) {
        long sec=Math.max(0,ms)/1000;
        return (sec/60)+":"+(sec%60<10?"0":"")+(sec%60);
    }
}
