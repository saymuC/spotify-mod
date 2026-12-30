package com.saymuc.spotifymod.ui.typography;

import java.util.*;
import java.util.function.ToIntFunction;

/** Unicode-safe bounded wrapping; callers cache layouts rather than recomputing per frame. */
public final class TextFlow {
    private TextFlow(){}
    public static String fit(String text,int width,ToIntFunction<String> measure){
        if(width<=0)return "";
        if(measure.applyAsInt(text)<=width)return text;
        if(measure.applyAsInt("…")>width)return "";
        int low=0,high=text.codePointCount(0,text.length());
        while(low<high){int mid=(low+high+1)/2;String part=text.substring(0,text.offsetByCodePoints(0,mid))+"…";
            if(measure.applyAsInt(part)<=width)low=mid;else high=mid-1;}
        return text.substring(0,text.offsetByCodePoints(0,low))+"…";
    }
    public static List<String> wrap(String text,int width,int maxLines,ToIntFunction<String> measure){
        if(width<=0||maxLines<=0||text.isEmpty())return Collections.emptyList();
        List<String> result=new ArrayList<>();int start=0;
        while(start<text.length()&&result.size()<maxLines){
            String rest=text.substring(start);
            if(result.size()==maxLines-1){result.add(fit(rest,width,measure));break;}
            int low=0,high=rest.codePointCount(0,rest.length());
            while(low<high){int mid=(low+high+1)/2;String part=rest.substring(0,rest.offsetByCodePoints(0,mid));if(measure.applyAsInt(part)<=width)low=mid;else high=mid-1;}
            if(low==0){result.add("");break;}
            int end=rest.offsetByCodePoints(0,low);
            if(end<rest.length()){
                int space=rest.lastIndexOf(' ',end);if(space>0&&space<end)end=space;
            }
            result.add(rest.substring(0,end).trim());start+=end;
            while(start<text.length()&&Character.isWhitespace(text.charAt(start)))start++;
        }
        return Collections.unmodifiableList(result);
    }
}
