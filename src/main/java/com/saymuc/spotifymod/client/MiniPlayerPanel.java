package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import static com.saymuc.spotifymod.client.HudProfile.Element;

/** The editor and world overlays share exactly the same rendering and bounds. */
final class MiniPlayerPanel {
    private static final String[] BUTTONS={"|<",">",">|","-","+","L"};
    private static final SpotifyKeys.Action[] KEYS={SpotifyKeys.Action.PREVIOUS,SpotifyKeys.Action.TOGGLE,
            SpotifyKeys.Action.NEXT,SpotifyKeys.Action.VOLUME_DOWN,SpotifyKeys.Action.VOLUME_UP,SpotifyKeys.Action.LYRICS};
    private final TextCache title=new TextCache(),artist=new TextCache(),line=new TextCache();
    private long timeCachePosition=-1,timeCacheDuration=-1;
    private String elapsed="0:00",total="0:00";

    void draw(GuiGraphics g,PanelLayout.Placement place,SpotifyService spotify,PlayerPreferences prefs,
              boolean interactive,boolean preview,int mouseX,int mouseY) {
        draw(g,place,spotify,prefs,interactive,preview,false,mouseX,mouseY);
    }
    void draw(GuiGraphics g,PanelLayout.Placement place,SpotifyService spotify,PlayerPreferences prefs,
              boolean interactive,boolean preview,boolean pencil,int mouseX,int mouseY) {
        var geometry=place.template(); var state=spotify.viewState(); var colors=prefs.profile().palette(); var custom=prefs.profile().colors();
        int panelBackground=custom.resolve(null,true,colors.background),panelAccent=custom.resolve(null,false,colors.accent);
        Font font=Minecraft.getInstance().font; int w=geometry.width(),h=geometry.height();
        long progressMs=PartyClient.get().active()&&!spotify.hasPremium()?state.positionMs():spotify.framePositionMs(); long now=System.nanoTime()/1_000_000;
        var pose=g.pose(); pose.pushMatrix();
        try {
            pose.translate((float)place.x(),(float)place.y()); pose.scale((float)place.scale());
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
                g.drawString(font,state.buffering()?"Loading":"Spotify",17,4,colors.muted,false);
            }
            if(geometry.visible(Element.COVER)) {
                var cover=geometry.rect(Element.COVER);
                Identifier tex=state.uri().isEmpty()?null:CoverTextures.get(state.uri());
                if(PartyClient.get().active()&&!spotify.hasPremium()&&state.coverId().matches("https://i\\.scdn\\.co/image/[0-9a-fA-F]{40,64}")){spotify.loadImage(state.coverId());tex=CoverTextures.get(state.coverId());}
                g.fill(cover.x(),cover.y(),cover.x()+cover.w(),cover.y()+cover.h(),custom.resolve(Element.COVER,true,colors.surface));
                if(tex!=null) {
                    int dim=Math.min(cover.w(),cover.h()),x=cover.x()+(cover.w()-dim)/2,y=cover.y()+(cover.h()-dim)/2;
                    g.blit(tex,x,y,x+dim,y+dim,0f,1f,0f,1f);
                } else fitted(g,font,"♪",cover,custom.resolve(Element.COVER,false,colors.muted),1);
            }
            String track=state.title().isBlank()?(preview?"Música de exemplo":spotify.isConnected()?"Nada tocando":"Spotify desconectado"):state.title();
            String performer=state.artist().isBlank()?(preview?"Artista de exemplo":"Abra "+SpotifyKeys.shortLabel(SpotifyKeys.Action.OPEN)):state.artist();
            if(geometry.visible(Element.TITLE)) { var b=geometry.rect(Element.TITLE); fillCustom(g,b,custom,Element.TITLE); drawText(g,font,title,track,b,custom.resolve(Element.TITLE,false,colors.text),now,0); }
            if(geometry.visible(Element.ARTIST)) { var b=geometry.rect(Element.ARTIST); fillCustom(g,b,custom,Element.ARTIST); drawText(g,font,artist,performer,b,custom.resolve(Element.ARTIST,false,colors.muted),now,0); }
            double lx=place.localX(mouseX),ly=place.localY(mouseY);
            for(int i=0;i<BUTTONS.length;i++) {
                if(!geometry.visible(PanelLayout.CONTROLS[i])) continue;
                var b=geometry.control(i); boolean hover=interactive&&b.contains(lx,ly);
                Element element=PanelLayout.CONTROLS[i];
                int color=custom.resolve(element,false,(i==1&&state.playing()||i==5&&prefs.lyricsEnabled())?panelAccent:colors.text);
                int background=custom.resolve(element,true,hover?colors.muted:colors.surface);
                if(background!=0)g.fill(b.x(),b.y(),b.x()+b.w(),b.y()+b.h(),background);
                boolean showLabel=prefs.showShortcutLabel(element);
                int labelH=showLabel?Math.max(1,(b.h()*2)/5):0;
                fitted(g,font,i==1&&state.playing()?"||":BUTTONS[i],new PanelLayout.Rect(b.x(),b.y(),b.w(),Math.max(1,b.h()-labelH)),color,1);
                if(showLabel)fitted(g,font,SpotifyKeys.shortLabel(KEYS[i]),new PanelLayout.Rect(b.x()+1,b.y()+b.h()-labelH,b.w()-2,labelH),custom.resolve(element,false,colors.muted),.60f);
            }
            if(geometry.visible(Element.LYRICS)) {
                String caption="Volume: "+state.volume()+"%"; long elapsedMs=now,durationMs=0;
                if(prefs.lyricsEnabled()) {
                    var lyrics=spotify.lyrics(); int index=state.uri().equals(lyrics.uri())?lyrics.indexAt(progressMs):-1;
                    if(index>=0) {
                        var lines=lyrics.lines(); caption=lines.get(index).text();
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
                drawText(g,font,line,caption,b,custom.resolve(Element.LYRICS,false,colors.muted),elapsedMs,durationMs);
            }
            if(geometry.visible(Element.PROGRESS)) {
                var b=geometry.rect(Element.PROGRESS); var bar=geometry.progress();
                if(timeCachePosition!=progressMs/1000){timeCachePosition=progressMs/1000;elapsed=MiniText.time(progressMs);}
                if(timeCacheDuration!=state.durationMs()/1000){timeCacheDuration=state.durationMs()/1000;total=MiniText.time(state.durationMs());}
                int left=bar.x()-b.x(),right=b.x()+b.w()-(bar.x()+bar.w());
                if(left>2) fitted(g,font,elapsed,new PanelLayout.Rect(b.x(),b.y(),left-2,b.h()),custom.resolve(Element.PROGRESS,false,colors.muted),.8f);
                if(right>2) fitted(g,font,total,new PanelLayout.Rect(bar.x()+bar.w()+2,b.y(),right-2,b.h()),custom.resolve(Element.PROGRESS,false,colors.muted),.8f);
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
        } finally {pose.popMatrix();}
    }
    private static void fillCustom(GuiGraphics g,PanelLayout.Rect b,HudProfile.Colors colors,Element e) {
        Integer value=colors.override(e,true);
        if(value!=null&&value!=0)g.fill(b.x(),b.y(),b.x()+b.w(),b.y()+b.h(),value);
    }
    static void fitted(GuiGraphics g,Font font,String value,PanelLayout.Rect b,int color,float maxScale) {
        if(value.isEmpty()||b.w()<=0||b.h()<=0)return;
        float s=Math.min(maxScale,Math.min((float)b.w()/Math.max(1,font.width(value)),(float)b.h()/font.lineHeight));
        var pose=g.pose();pose.pushMatrix();
        pose.translate(b.x()+b.w()/2f,b.y()+(b.h()-font.lineHeight*s)/2f);pose.scale(s);
        g.drawCenteredString(font,value,0,0,color);pose.popMatrix();
    }
    private static void drawText(GuiGraphics g,Font font,TextCache cache,String text,PanelLayout.Rect b,int color,long elapsed,long duration) {
        if(text.isBlank()||b.w()<1||b.h()<1)return;
        var pages=cache.prepare(font,text,b.w(),b.h());
        var rows=pages.page(duration>0?elapsed:Math.max(0,elapsed-cache.started),duration);
        float scale=cache.scale;var pose=g.pose();pose.pushMatrix();pose.translate(b.x(),b.y());pose.scale(scale);
        int row=0;
        for(String s:rows) {
            // A single unusually wide Unicode glyph may exceed a very small custom box.
            // Fit that row rather than let it overflow or split a surrogate pair.
            float fit=Math.min(1f,(float)b.w()/(scale*Math.max(1,font.width(s))));
            if(fit<1f) { pose.pushMatrix();pose.translate(0,row*font.lineHeight);pose.scale(fit);g.drawString(font,s,0,0,color,false);pose.popMatrix(); }
            else g.drawString(font,s,0,row*font.lineHeight,color,false);
            row++;
        }
        pose.popMatrix();
    }
    private static final class TextCache {
        Font font;String text="";int w=-1,h=-1;float scale;long started;MiniText.Pages pages;
        MiniText.Pages prepare(Font f,String t,int width,int height) {
            if(f!=font||!t.equals(text)||w!=width||h!=height) {
                font=f;text=t;w=width;h=height;started=System.nanoTime()/1_000_000;
                scale=Math.min(1f,(float)height/f.lineHeight);
                pages=MiniText.prepare(t,(int)(width/scale),(int)(height/scale),f.lineHeight,f::width);
                // A short phrase gets the full box; slightly reduce the font instead of cutting.
                if(pages.count()>1 && scale>.68f) {
                    scale=.68f;pages=MiniText.prepare(t,(int)(width/scale),(int)(height/scale),f.lineHeight,f::width);
                }
            }
            return pages;
        }
    }
}
