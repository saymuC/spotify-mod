package com.saymuc.spotifymod.client;

import static com.saymuc.spotifymod.client.HudProfile.Element;

/** The editor and world overlays share exactly the same rendering and bounds. */
final class HudRenderer {
    private static final String[] BUTTONS={"|<",">",">|","-","+","L"};
    private static final String[] KEYS={"PREVIOUS","TOGGLE","NEXT","VOLUME_DOWN","VOLUME_UP","LYRICS"};
    private final TextCache title=new TextCache(),artist=new TextCache(),line=new TextCache(),nextLine=new TextCache();
    private long timeCachePosition=-1,timeCacheDuration=-1;
    private String elapsed="0:00",total="0:00";

    record View(PlaybackState state,Lyrics lyrics,long progressMs,boolean connected) {}
    void draw(HudCanvas g,PanelLayout.Placement place,View view,PlayerPreferences prefs,
              boolean interactive,boolean preview,boolean pencil,int mouseX,int mouseY) {
        var geometry=place.template(); var state=view.state(); var colors=prefs.profile().palette(); var custom=prefs.profile().colors();
        int panelBackground=custom.resolve(null,true,colors.background),panelAccent=custom.resolve(null,false,colors.accent);
        int w=geometry.width(),h=geometry.height();
        long progressMs=view.progressMs(); long now=System.nanoTime()/1_000_000;
        g.push();
        try {
            g.translate((float)place.x(),(float)place.y()); g.scale((float)place.scale());
            boolean simple=geometry.simple();
            if(panelBackground!=0&&(!simple||custom.override(null,true)!=null))g.fill(0,0,w,h,panelBackground);
            if(!simple)g.fill(0,0,w,1,panelAccent);
            if(interactive&&(!simple||pencil||place.contains(mouseX,mouseY))) {
                g.fill(1,1,w-1,13,colors.surface);
                g.fill(w/2-12,5,w/2+12,7,colors.muted); g.fill(w/2-12,9,w/2+12,11,colors.muted);
                if(pencil) {
                    var e=geometry.edit(); g.fill(e.x(),e.y(),e.x()+e.w(),e.y()+e.h(),colors.accent);
                    int penX=e.x()+e.w()/2-4,penY=e.y()+2;
                    for(int i=0;i<7;i++)g.fill(penX+i,penY+6-i,penX+i+2,penY+8-i,0xFF142021);
                    g.fill(w-5,h-2,w-1,h-1,colors.muted);g.fill(w-2,h-5,w-1,h-1,colors.muted);
                }
            } else if(!simple) {
                g.fill(8,6,12,10,state.playing()?panelAccent:colors.muted);
                g.text(state.buffering()?"Loading":"Spotify",17,4,colors.muted);
            }
            if(geometry.visible(Element.COVER)) {
                var cover=geometry.rect(Element.COVER);

                g.fill(cover.x(),cover.y(),cover.x()+cover.w(),cover.y()+cover.h(),custom.resolve(Element.COVER,true,colors.surface));
                int dim=Math.min(cover.w(),cover.h()),x=cover.x()+(cover.w()-dim)/2,y=cover.y()+(cover.h()-dim)/2;
                if(state.uri().isEmpty()||!g.cover(state.uri(),x,y,dim))
                    fitted(g,"♪",cover,custom.resolve(Element.COVER,false,colors.muted),1);
            }
            String track=state.title().isBlank()?(preview?"Música de exemplo":view.connected()?"Nada tocando":"Spotify desconectado"):state.title();
            String performer=state.artist().isBlank()?(preview?"Artista de exemplo":"Abra "+g.keyLabel("OPEN")):state.artist();
            if(geometry.visible(Element.TITLE)) { var b=geometry.rect(Element.TITLE); fillCustom(g,b,custom,Element.TITLE); drawText(g,title,track,b,custom.resolve(Element.TITLE,false,colors.text),now,0,(float)geometry.box(Element.TITLE).textScale(),geometry.box(Element.TITLE).alignment()); }
            if(geometry.visible(Element.ARTIST)) { var b=geometry.rect(Element.ARTIST); fillCustom(g,b,custom,Element.ARTIST); drawText(g,artist,performer,b,custom.resolve(Element.ARTIST,false,colors.muted),now,0,(float)geometry.box(Element.ARTIST).textScale(),geometry.box(Element.ARTIST).alignment()); }
            double lx=place.localX(mouseX),ly=place.localY(mouseY);
            for(int i=0;i<BUTTONS.length;i++) {
                if(!geometry.visible(PanelLayout.CONTROLS[i])) continue;
                var b=geometry.control(i); boolean hover=interactive&&b.contains(lx,ly);
                Element element=PanelLayout.CONTROLS[i];
                int color=custom.resolve(element,false,(i==1&&state.playing()||i==5&&prefs.lyricsEnabled())?panelAccent:colors.text);
                int background=custom.resolve(element,true,hover?colors.muted:colors.surface);
                if(background!=0)g.fill(b.x(),b.y(),b.x()+b.w(),b.y()+b.h(),background);
                boolean showLabel=prefs.showShortcutLabel(element);
                float fontScale=(float)geometry.box(element).textScale();
                int labelH=showLabel?Math.max(1,(b.h()*2)/5):0;
                fitted(g,i==1&&state.playing()?"||":BUTTONS[i],new PanelLayout.Rect(b.x(),b.y(),b.w(),Math.max(1,b.h()-labelH)),color,fontScale,geometry.box(element).alignment());
                if(showLabel)fitted(g,g.keyLabel(KEYS[i]),new PanelLayout.Rect(b.x()+1,b.y()+b.h()-labelH,b.w()-2,labelH),custom.resolve(element,false,colors.muted),.60f*fontScale,geometry.box(element).alignment());
            }
            if(geometry.visible(Element.LYRICS)) {
                String caption="Volume: "+state.volume()+"%"; long elapsedMs=now,durationMs=0; Lyrics activeLyrics=null; int current=-1;
                if(prefs.lyricsEnabled()) {
                    var lyrics=view.lyrics(); int index=state.uri().equals(lyrics.uri())?lyrics.indexAt(progressMs):-1;
                    if(index>=0) {
                        var lines=lyrics.lines(); caption=lines.get(index).text(); activeLyrics=lyrics; current=index;
                        elapsedMs=Math.max(0,progressMs-lines.get(index).timeMs());
                        long end=index+1<lines.size()?lines.get(index+1).timeMs():state.durationMs();
                        durationMs=Math.max(1,end-lines.get(index).timeMs());
                    } else if(preview) caption="Uma letra de exemplo para personalizar o seu miniplayer";
                    else if(state.uri().isEmpty()) caption="";
                    else if(!state.uri().equals(lyrics.uri())||lyrics.searching()) caption="Buscando letra...";
                    else if(lyrics.failed()) caption="Letra indisponível";
                    else caption=lyrics.lines().isEmpty()?"Sem letra sincronizada":"";
                }
                var b=geometry.rect(Element.LYRICS); fillCustom(g,b,custom,Element.LYRICS);
                var spec=geometry.box(Element.LYRICS);
                int lyricColor=custom.resolve(Element.LYRICS,false,colors.muted);
                if(activeLyrics!=null&&b.w()>0&&b.h()>0&&current+1<activeLyrics.lines().size()){
                    double transition=Math.max(0,Math.min(1,activeLyrics.cursorAt(progressMs)-current));
                    if(transition>0){
                        drawAnimatedLyrics(g,b,caption,activeLyrics.lines().get(current+1).text(),lyricColor,
                            elapsedMs,durationMs,(float)spec.textScale(),spec.alignment(),transition);
                    }else drawText(g,line,caption,b,lyricColor,elapsedMs,durationMs,(float)spec.textScale(),spec.alignment());
                }else drawText(g,line,caption,b,lyricColor,elapsedMs,durationMs,(float)spec.textScale(),spec.alignment());
            }
            if(geometry.visible(Element.PROGRESS)) {
                var b=geometry.rect(Element.PROGRESS); var bar=geometry.progress();
                if(timeCachePosition!=progressMs/1000){timeCachePosition=progressMs/1000;elapsed=MiniText.time(progressMs);}
                if(timeCacheDuration!=state.durationMs()/1000){timeCacheDuration=state.durationMs()/1000;total=MiniText.time(state.durationMs());}
                float textScale=(float)geometry.box(Element.PROGRESS).textScale();
                int left=bar.x()-b.x(),right=b.x()+b.w()-(bar.x()+bar.w());
                if(left>2) fitted(g,elapsed,new PanelLayout.Rect(b.x(),b.y(),left-2,b.h()),custom.resolve(Element.PROGRESS,false,colors.muted),.8f*textScale,geometry.box(Element.PROGRESS).alignment());
                if(right>2) fitted(g,total,new PanelLayout.Rect(bar.x()+bar.w()+2,b.y(),right-2,b.h()),custom.resolve(Element.PROGRESS,false,colors.muted),.8f*textScale,geometry.box(Element.PROGRESS).alignment());
                g.fill(bar.x(),bar.y(),bar.x()+bar.w(),bar.y()+bar.h(),custom.resolve(Element.PROGRESS,true,colors.surface));
                double fraction=state.durationMs()<=0?0:Math.max(0,Math.min(1,(double)progressMs/state.durationMs()));
                int fill=(int)Math.round(bar.w()*fraction);
                if(fill>0)g.fill(bar.x(),bar.y(),bar.x()+fill,bar.y()+bar.h(),custom.resolve(Element.PROGRESS,false,panelAccent));
            }
            if(geometry.visible(Element.INDICATOR)) {
                var b=geometry.rect(Element.INDICATOR);
                fillCustom(g,b,custom,Element.INDICATOR);
                int gap=b.w()>=7?1:0,barW=Math.max(1,(b.w()-2*gap)/3);
                int baseline=b.y()+b.h(),start=b.x()+Math.max(0,(b.w()-3*barW-2*gap)/2);
                int color=custom.resolve(Element.INDICATOR,false,PlayingIndicator.GREEN);
                for(int i=0;i<3;i++) {
                    int left=start+i*(barW+gap);if(left>=b.x()+b.w())break;
                    int bh=Math.max(1,(int)Math.round(b.h()*PlayingIndicator.height(i,now*1_000_000L,state.playing()&&!state.buffering())));
                    g.fill(left,baseline-bh,Math.min(left+barW,b.x()+b.w()),baseline,color);
                }
            }
        } finally {g.pop();}
    }
    private static void fillCustom(HudCanvas g,PanelLayout.Rect b,HudProfile.Colors colors,Element e) {
        Integer value=colors.override(e,true);
        if(value!=null&&value!=0)g.fill(b.x(),b.y(),b.x()+b.w(),b.y()+b.h(),value);
    }
    static void fitted(HudCanvas g,String value,PanelLayout.Rect b,int color,float maxScale) {
        fitted(g,value,b,color,maxScale,HudProfile.Alignment.DEFAULT);
    }
    static void fitted(HudCanvas g,String value,PanelLayout.Rect b,int color,float maxScale,HudProfile.Alignment align) {
        if(value.isEmpty()||b.w()<=0||b.h()<=0)return;
        float s=Math.min(maxScale,Math.min((float)b.w()/Math.max(1,g.width(value)),(float)b.h()/g.lineHeight()));
        g.push();
        g.translate(b.x()+align.resolve(true).offset(b.w(),g.width(value)*s),b.y()+(b.h()-g.lineHeight()*s)/2f);g.scale(s);
        g.text(value,0,0,color);g.pop();
    }
    private void drawAnimatedLyrics(HudCanvas g,PanelLayout.Rect b,String current,String next,int color,long elapsed,long duration,
                                    float desired,HudProfile.Alignment align,double transition){
        // Use the same timed smoothstep as the main player. One-line boxes still animate
        // with a crossfade/scale; text always stays inside the logical bounds.
        var oldRows=line.prepare(g,current,b.w(),b.h(),desired).page(elapsed,duration);
        var newRows=nextLine.prepare(g,next,b.w(),b.h(),desired).page(0,0);
        float oldScale=line.scale*(1f-.12f*(float)transition),newScale=nextLine.scale*(.88f+.12f*(float)transition);
        float oldHeight=oldRows.size()*g.lineHeight()*oldScale,newHeight=newRows.size()*g.lineHeight()*newScale;
        float oldY=(float)(-transition*Math.max(0,b.h()-oldHeight)/2);
        float newY=(float)((1-transition)*Math.max(0,b.h()-newHeight));
        if(transition<.98)drawRows(g,b,oldRows,oldScale,align,fade(color,1-transition),Math.max(0,oldY));
        if(transition>.02)drawRows(g,b,newRows,newScale,align,fade(color,transition),newY);
    }
    private static int fade(int color,double factor){return (color&0xFFFFFF)|((int)Math.round((color>>>24)*Math.max(0,Math.min(1,factor)))<<24);}
    private static void drawText(HudCanvas g,TextCache cache,String text,PanelLayout.Rect b,int color,long elapsed,long duration,float desired,HudProfile.Alignment align) {
        if(text.isBlank()||b.w()<1||b.h()<1)return;
        var pages=cache.prepare(g,text,b.w(),b.h(),desired);
        var rows=pages.page(duration>0?elapsed:Math.max(0,elapsed-cache.started),duration);
        drawRows(g,b,rows,cache.scale,align,color,0);
    }
    private static void drawRows(HudCanvas g,PanelLayout.Rect b,java.util.List<String> rows,float scale,HudProfile.Alignment align,int color,float y){
        if((color>>>24)<5)return;
        for(String row:rows){
            float fit=Math.min(scale,(float)b.w()/Math.max(1,g.width(row)));
            if(y+g.lineHeight()*fit>b.h()+.001f)break;
            float x=align.resolve(false).offset(b.w(),g.width(row)*fit);
            g.push();try{g.translate(b.x()+x,b.y()+y);g.scale(fit);g.text(row,0,0,color);}finally{g.pop();}
            y+=g.lineHeight()*scale;
        }
    }
    private static final class TextCache {
        Object font;String text="";int w=-1,h=-1;float scale,desired;long started;MiniText.Pages pages;
        MiniText.Pages prepare(HudCanvas f,String t,int width,int height,float requested) {
            if(f.fontIdentity()!=font||!t.equals(text)||w!=width||h!=height||desired!=requested) {
                font=f.fontIdentity();text=t;w=width;h=height;desired=requested;started=System.nanoTime()/1_000_000;
                scale=Math.min(requested,(float)height/f.lineHeight());
                pages=MiniText.prepare(t,(int)(width/scale),(int)(height/scale),f.lineHeight(),f::width);
                // A short phrase gets the full box; slightly reduce the font instead of cutting.
                if(pages.count()>1 && requested==1f && scale>.68f) {
                    scale=.68f;pages=MiniText.prepare(t,(int)(width/scale),(int)(height/scale),f.lineHeight(),f::width);
                }
            }
            return pages;
        }
    }
}

