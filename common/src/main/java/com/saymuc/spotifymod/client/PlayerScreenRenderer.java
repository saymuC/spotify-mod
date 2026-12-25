package com.saymuc.spotifymod.client;

import java.util.ArrayList;
import java.util.List;

/** One now-playing and animated lyric renderer, shared by Fabric and Forge. No IO in the render path. */
final class PlayerScreenRenderer {
    private static final int TEXT=0xFFFFFFFF,MUTED=0xFFBFC8CC,ACCENT=0xFF65D6A4;
    private Lyrics cached;
    private Object font;
    private int cachedWidth;
    private List<List<String>> rows=List.of();
    private double[] centres=new double[0];

    void draw(HudCanvas g,PlayerScreenLayout l,PlaybackState state,Lyrics lyrics,long position,String health){
        int x=l.playerX(),w=l.playerW(),size=l.coverSize();
        if(size>0){
            int cx=x+(w-size)/2;
            g.fill(cx,32,cx+size,32+size,0xFF202020);
            if(!state.uri().isEmpty())g.cover(state.uri(),cx,32,size);
        }
        label(g,state.title().isBlank()?"Nada tocando":state.title(),x,l.titleY(),w,ACCENT);
        label(g,state.artist(),x,l.titleY()+11,w,TEXT);
        int y=l.progressY();
        g.fill(x,y,x+w,y+4,0xFF455259);
        double fraction=state.durationMs()<=0?0:Math.max(0,Math.min(1,(double)position/state.durationMs()));
        int fill=(int)Math.round(w*fraction);
        if(fill>0)g.fill(x,y,x+fill,y+4,ACCENT);
        label(g,MiniText.time(position)+" / "+MiniText.time(state.durationMs()),x,y+7,w,TEXT);
        String status=health==null?"":health;
        String[] actions={"PREVIOUS","TOGGLE","NEXT","SHUFFLE"};
        for(int i=0;i<actions.length;i++){
            String key=g.keyLabel(actions[i]);
            if(key!=null&&!key.isBlank())HudRenderer.fitted(g,key,
                new PanelLayout.Rect(l.transportX(i),l.controlsY()+20,l.transportW(i),10),MUTED,.8f);
        }
        drawVolume(g,l,state.volume());
        if(!status.isBlank())label(g,status,x,l.lyricsY(),w,0xFFFFC04D);
        int top=l.lyricsY()+(status.isBlank()?0:12);
        drawLyrics(g,lyrics,state.uri(),position,x,top,w,l.lyricsBottom());
    }
    private static void label(HudCanvas g,String value,int x,int y,int w,int color){
        String text=DisplayText.fit(value,w,g::width);if(!text.isEmpty())g.text(text,x,y,color);
    }
    static void drawVolume(HudCanvas g,PlayerScreenLayout l,int volume){
        String value="Volume "+volume+"%";
        HudRenderer.fitted(g,value,new PanelLayout.Rect(l.volumeLabelX(),l.volumeY(),l.volumeLabelW(),20),TEXT,1);
    }
    private void layout(HudCanvas g,Lyrics lyrics,int w){
        if(cached==lyrics&&font==g.fontIdentity()&&cachedWidth==w)return;
        cached=lyrics;font=g.fontIdentity();cachedWidth=w;
        List<List<String>> lines=new ArrayList<>();centres=new double[lyrics.lines().size()];
        int previous=0;
        for(int i=0;i<centres.length;i++){
            List<String> r=TextWrap.wrap(lyrics.lines().get(i).text(),Math.max(1,w-4),g::width);
            lines.add(r);int h=Math.max(1,r.size())*(g.lineHeight()+2);
            if(i>0)centres[i]=centres[i-1]+(previous+h)/2.0+4;
            previous=h;
        }
        rows=List.copyOf(lines);
    }
    private void drawLyrics(HudCanvas g,Lyrics lyrics,String uri,long pos,int x,int top,int w,int bottom){
        if(bottom-top<g.lineHeight()||uri.isEmpty()||lyrics==null||!uri.equals(lyrics.uri()))return;
        if(lyrics.lines().isEmpty()){
            label(g,lyrics.searching()?"Buscando letra...":lyrics.failed()?"Letra indisponível":"Sem letra",x,top,w,MUTED);return;
        }
        layout(g,lyrics,w);
        double cursor=lyrics.cursorAt(pos);
        int anchor=Math.max(0,Math.min(centres.length-1,(int)Math.floor(cursor)));
        double cursorY=centres[anchor]+(cursor-anchor)*(anchor+1<centres.length?centres[anchor+1]-centres[anchor]:0);
        int current=lyrics.indexAt(pos);
        double middle=(top+bottom)/2.0;
        for(int i=Math.max(0,anchor-5);i<Math.min(rows.size(),anchor+6);i++){
            double away=Math.abs(i-cursor);
            float scale=1f-.20f*(float)Math.min(1,away/2);
            int alpha=(int)Math.round(255*Math.max(.35,1-away/6));
            int color=(alpha<<24)|(i==current?0x65D6A4:0xBFC8CC);
            List<String> line=rows.get(i);
            float ly=(float)(middle+centres[i]-cursorY-line.size()*(g.lineHeight()+2)*scale/2);
            for(String value:line){
                if(ly>=top&&ly+g.lineHeight()*scale<=bottom){
                    float fit=Math.min(scale,(float)w/Math.max(1,g.width(value)));
                    g.push();try{g.translate(x,ly);g.scale(fit);g.text(value,0,0,color);}finally{g.pop();}
                }
                ly+=(g.lineHeight()+2)*scale;
            }
        }
    }
}
