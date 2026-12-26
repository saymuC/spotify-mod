package com.saymuc.spotifymod.client;

import java.text.Normalizer;

/** Normalize invisible separators from music metadata/LRC without stripping accents or scripts. */
final class DisplayText {
    private DisplayText(){}
    static String clean(String text) {
        if(text==null||text.isEmpty())return "";
        StringBuilder out=new StringBuilder(text.length());
        for(int i=0;i<text.length();){
            int cp=text.codePointAt(i);i+=Character.charCount(cp);
            if(Character.isWhitespace(cp)||Character.isSpaceChar(cp)||cp==0x200B)out.append(' ');
            else if(Character.getType(cp)==Character.FORMAT||Character.isISOControl(cp)||cp==0xFFFD)continue;
            else out.appendCodePoint(cp);
        }
        return Normalizer.normalize(out.toString(),Normalizer.Form.NFC).strip();
    }
    static String fit(String text,int width,java.util.function.ToIntFunction<String> measure){
        String value=clean(text);
        if(width<=0)return "";
        int end=value.length();
        while(end>0&&measure.applyAsInt(value.substring(0,end))>width)
            end=value.offsetByCodePoints(end,-1);
        return value.substring(0,end);
    }
}
