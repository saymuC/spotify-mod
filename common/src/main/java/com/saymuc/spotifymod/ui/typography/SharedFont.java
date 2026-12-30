package com.saymuc.spotifymod.ui.typography;

import com.saymuc.spotifymod.ui.render.TextStyle;
import java.util.Arrays;
import java.util.Base64;

/** One deterministic glyph atlas/metrics for both game versions. No platform font fallback. */
public final class SharedFont {
    public static final int WIDTH=GlyphAtlasData.WIDTH, HEIGHT=GlyphAtlasData.HEIGHT, CELL=GlyphAtlasData.CELL;
    public static final int FALLBACK=0x25a1;
    private static final int FALLBACK_INDEX=Arrays.binarySearch(GlyphAtlasData.CODE_POINTS,FALLBACK);
    public static final String LICENSE="SUI Sans bitmap atlas derived from DejaVu Sans 2.37\nSource: https://dejavu-fonts.github.io/\n\nCopyright: Copyright (c) 2003 by Bitstream, Inc. All Rights Reserved. \n Bitstream Vera is a trademark of Bitstream, Inc.\n DejaVu changes are in public domain.\nLicense: bitstream-vera\n Permission is hereby granted, free of charge, to any person obtaining a copy\n of the fonts accompanying this license (\"Fonts\") and associated\n documentation files (the \"Font Software\"), to reproduce and distribute the\n Font Software, including without limitation the rights to use, copy, merge,\n publish, distribute, and/or sell copies of the Font Software, and to permit\n persons to whom the Font Software is furnished to do so, subject to the\n following conditions:\n .\n The above copyright and trademark notices and this permission notice shall\n be included in all copies of one or more of the Font Software typefaces.\n .\n The Font Software may be modified, altered, or added to, and in particular\n the designs of glyphs or characters in the Fonts may be modified and\n additional glyphs or characters may be added to the Fonts, only if the fonts\n are renamed to names not containing either the words \"Bitstream\" or the word\n \"Vera\".\n .\n This License becomes null and void to the extent applicable to Fonts or Font\n Software that has been modified and is distributed under the \"Bitstream\n Vera\" names.\n .\n The Font Software may be sold as part of a larger software package but no\n copy of one or more of the Font Software typefaces may be sold by itself.\n .\n THE FONT SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS\n OR IMPLIED, INCLUDING BUT NOT LIMITED TO ANY WARRANTIES OF MERCHANTABILITY,\n FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT OF COPYRIGHT, PATENT,\n TRADEMARK, OR OTHER RIGHT. IN NO EVENT SHALL BITSTREAM OR THE GNOME\n FOUNDATION BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, INCLUDING\n ANY GENERAL, SPECIAL, INDIRECT, INCIDENTAL, OR CONSEQUENTIAL DAMAGES,\n WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF\n THE USE OR INABILITY TO USE THE FONT SOFTWARE OR FROM OTHER DEALINGS IN THE\n FONT SOFTWARE.\n .\n Except as contained in this notice, the names of Gnome, the Gnome\n Foundation, and Bitstream Inc., shall not be used in advertising or\n otherwise to promote the sale, use or other dealings in this Font Software\n without prior written authorization from the Gnome Foundation or Bitstream\n Inc., respectively. For further information, contact: fonts at gnome dot\n org.\n";
    private SharedFont(){}
    /** Decode once during screen initialization, never on render. Caller owns bytes. */
    public static byte[] png(){
        StringBuilder data=new StringBuilder();
        for(String part:GlyphAtlasData.PNG)data.append(part);
        return Base64.getDecoder().decode(data.toString());
    }
    public static boolean supports(int cp){return Arrays.binarySearch(GlyphAtlasData.CODE_POINTS,cp)>=0;}
    public static int glyph(int cp,boolean bold){
        int i=Arrays.binarySearch(GlyphAtlasData.CODE_POINTS,cp);
        return (i<0?FALLBACK_INDEX:i)+(bold?GlyphAtlasData.CODE_POINTS.length:0);
    }
    public static int sourceX(int glyph){return (glyph%GlyphAtlasData.COLS)*CELL;}
    public static int sourceY(int glyph){return (glyph/GlyphAtlasData.COLS)*CELL;}
    public static int scaled(int n,TextStyle style){return Math.round(n*style.size/16f);}
    public static int advance(int glyph,TextStyle style){return Math.max(1,scaled(GlyphAtlasData.ADVANCES[glyph],style));}
    public static int lineHeight(TextStyle style){return Math.max(1,scaled(20,style));}
    public static int width(String text,TextStyle style){
        int width=0;
        for(int i=0;i<text.length();){int cp=text.codePointAt(i);i+=Character.charCount(cp);width+=advance(glyph(cp,style.bold),style);}
        return width;
    }
    @FunctionalInterface public interface GlyphSink {
        void draw(int glyph,int x,int y,int size,int color);
    }
    public static void draw(String text,int x,int y,TextStyle style,GlyphSink sink){
        int size=Math.max(1,scaled(CELL,style)), offset=scaled(2,style);
        for(int i=0;i<text.length();){
            int cp=text.codePointAt(i);i+=Character.charCount(cp);
            int glyph=glyph(cp,style.bold);
            if(cp!=' '&&cp!=160)sink.draw(glyph,x-offset,y-offset,size,style.color);
            x+=advance(glyph,style);
        }
    }
}
