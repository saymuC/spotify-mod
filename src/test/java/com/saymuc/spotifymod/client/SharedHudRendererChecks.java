package com.saymuc.spotifymod.client;

import java.util.List;

/** Offline recording canvas is also runnable without Minecraft or JUnit. */
public final class SharedHudRendererChecks {
    public static void main(String[] args){run();}
    static void run(){
        HudRenderer renderer=new HudRenderer();
        PlayerPreferences p=PlayerPreferences.DEFAULT;
        var state=new PlaybackState("spotify:track:fixture","Fixture title with a very long Unicode phrase — música 𝄞","Test artist","",180000,30000,true,50,false,"");
        var view=new HudRenderer.View(state,new Lyrics(state.uri(),false,List.of(new Lyrics.Line(0,"Fixture text"))),30000,true);
        for(var format:PlayerPreferences.Format.values()){
            var profile=HudProfile.defaults(format,1);
            if(format==PlayerPreferences.Format.CUSTOM)profile=profile.withBox(HudProfile.Element.PLAY,PanelLayout.showBox(profile,HudProfile.Element.PLAY));
            profile=profile.withColor(HudProfile.Element.PLAY,true,0);
            var prefs=p.withProfile(profile);
            for(int w:new int[]{160,320,854,1920}){
                var placement=PanelLayout.place(profile,prefs.hudPosition(),w,Math.max(90,w/2));
                Canvas c=new Canvas(w,Math.max(90,w/2));renderer.draw(c,placement,view,prefs,true,true,false,-1,-1);
                require(c.depth==0,"unbalanced canvas transforms");
                var template=placement.template();
                for(var e:HudProfile.Element.values()){
                    var b=template.rect(e);
                    require(b.x()>=0&&b.y()>=0&&b.x()+b.w()<=template.width()&&b.y()+b.h()<=template.height(),"element outside template");
                }
                if(template.visible(HudProfile.Element.PLAY)){
                    var b=template.rect(HudProfile.Element.PLAY);
                    require(c.texts.contains("||"),"transparent button lost its icon");
                    require(!c.fills.contains(b),"transparent button still receives a background");
                }
            }
        }
        // Every text element keeps a bounded size and geometry when resized or moved.
        for(var format:PlayerPreferences.Format.values()){
            var profile=HudProfile.defaults(format,1);
            for(var e:HudProfile.Element.values()){
                if(!e.hasText())continue;
                var before=PanelLayout.template(profile).box(e);
                var bigger=PanelLayout.resizeText(profile,e,.5);
                var box=PanelLayout.template(bigger).box(e);
                require(Math.abs(box.textScale()-1.5)<.001,"text size was not persisted");
                require(box.w()>=before.w()&&box.h()>=before.h(),"box did not grow");
                require(box.move(.1,.1).textScale()==box.textScale(),"move lost text size");
                require(box.shown(false).textScale()==box.textScale(),"hide lost text size");
                var smaller=PanelLayout.resizeText(bigger,e,-.5);
                require(PanelLayout.template(smaller).box(e).textScale()==1,"text size did not shrink");
                var viewPrefs=p.withProfile(bigger);
                Canvas sized=new Canvas(320,180);
                renderer.draw(sized,PanelLayout.place(bigger,viewPrefs.hudPosition(),320,180),view,viewPrefs,true,true,false,-1,-1);
                require(sized.depth==0,"sized drawing leaked transforms");
                var other=format==PlayerPreferences.Format.WIDE?PlayerPreferences.Format.COMPACT:PlayerPreferences.Format.WIDE;
                require(PanelLayout.template(bigger.withFormat(other,1).withFormat(format,1)).box(e).textScale()==1.5,"format switch lost text scale");
            }
        }
        var animLyrics=new Lyrics(state.uri(),false,List.of(new Lyrics.Line(0,"Primeira"),new Lyrics.Line(1000,"Segunda")));
        for(var format:PlayerPreferences.Format.values()){
            var prof=HudProfile.defaults(format,1);
            var e=HudProfile.Element.LYRICS;
            prof=prof.withBox(e,PanelLayout.template(prof).box(e).shown(true).withAlignment(HudProfile.Alignment.CENTER));
            var prefs=p.withProfile(prof).withLyrics(true);
            var place2=PanelLayout.place(prof,prefs.hudPosition(),512,320);
            Canvas first=new Canvas(512,320);renderer.draw(first,place2,new HudRenderer.View(state,animLyrics,500,true),prefs,false,false,false,-1,-1);
            Canvas transition=new Canvas(512,320);renderer.draw(transition,place2,new HudRenderer.View(state,animLyrics,850,true),prefs,false,false,false,-1,-1);
            Canvas second=new Canvas(512,320);renderer.draw(second,place2,new HudRenderer.View(state,animLyrics,1000,true),prefs,false,false,false,-1,-1);
            require(first.texts.contains("Primeira")&&transition.texts.contains("Primeira")&&transition.texts.contains("Segunda")&&second.texts.contains("Segunda"),"timed lyric animation missing in "+format);
            var box=PanelLayout.template(prof).box(e);
            require(box.move(.1,.1).alignment()==HudProfile.Alignment.CENTER&&box.resize(.3,.4).alignment()==HudProfile.Alignment.CENTER,"alignment lost while editing");
            require(PanelLayout.template(PanelLayout.resizeText(prof,e,.1)).box(e).alignment()==HudProfile.Alignment.CENTER,"alignment lost on font resize");
        }
        require(HudProfile.Alignment.LEFT.offset(100,20)==0&&HudProfile.Alignment.CENTER.offset(100,20)==40&&HudProfile.Alignment.RIGHT.offset(100,20)==80,"alignment offsets");
        Canvas c=new Canvas(320,180);var place=PanelLayout.place(p.profile(),p.hudPosition(),320,180);
        long start=System.nanoTime();
        for(int i=0;i<10000;i++){c.clear();renderer.draw(c,place,view,p,false,false,false,-1,-1);}
        require(c.depth==0,"render stack leaks");
        require(System.nanoTime()-start<5_000_000_000L,"excessive recording renderer CPU time");
        System.out.printf("PASS shared HUD drawing (5 formats, 4 viewport sizes, 10k recording renders %.1f ms)%n",(System.nanoTime()-start)/1e6);
    }
    private static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private static final class Canvas implements HudCanvas{
        int depth;
        final int viewportW,viewportH;
        float tx,ty,scale=1;
        final java.util.ArrayDeque<float[]> transforms=new java.util.ArrayDeque<>();
        final java.util.List<String> texts=new java.util.ArrayList<>();
        final java.util.List<PanelLayout.Rect> fills=new java.util.ArrayList<>();
        Canvas(int w,int h){viewportW=w;viewportH=h;}
        void clear(){texts.clear();fills.clear();}
        public void push(){depth++;transforms.push(new float[]{tx,ty,scale});}
        public void pop(){depth--;require(depth>=0,"negative stack depth");float[] t=transforms.pop();tx=t[0];ty=t[1];scale=t[2];}
        public void translate(float x,float y){tx+=x*scale;ty+=y*scale;}
        public void scale(float s){scale*=s;}
        private void bounds(float x,float y,float right,float bottom){
            require(tx+scale*x>=-1&&ty+scale*y>=-1&&tx+scale*right<=viewportW+1&&ty+scale*bottom<=viewportH+1,
                    "draw escaped viewport");
        }
        public void fill(int x,int y,int r,int b,int c){bounds(x,y,r,b);fills.add(new PanelLayout.Rect(x,y,r-x,b-y));}
        public void text(String s,int x,int y,int c){bounds(x,y,x+width(s),y+lineHeight());texts.add(s);}
        public void centered(String s,int x,int y,int c){float half=width(s)/2f;bounds(x-half,y,x+half,y+lineHeight());texts.add(s);}
        public int width(String s){return s.codePointCount(0,s.length())*6;}public int lineHeight(){return 9;}public Object fontIdentity(){return Canvas.class;}
        public boolean cover(String uri,int x,int y,int size){return false;}public String keyLabel(String a){return "K";}
    }
}

