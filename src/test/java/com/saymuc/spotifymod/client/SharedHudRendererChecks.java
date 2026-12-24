package com.saymuc.spotifymod.client;

import java.util.List;

/** Offline recording canvas is also runnable without Minecraft or JUnit. */
public final class SharedHudRendererChecks {
    public static void main(String[] args){run();}
    static void run(){
        HudRenderer renderer=new HudRenderer();
        PlayerPreferences p=PlayerPreferences.DEFAULT;
        var state=new PlaybackState("spotify:track:fixture","Fixture title","Test artist","",180000,30000,true,50,false,"");
        var view=new HudRenderer.View(state,new Lyrics(state.uri(),false,List.of(new Lyrics.Line(0,"Fixture text"))),30000,true);
        for(var format:PlayerPreferences.Format.values()){
            var profile=HudProfile.defaults(format,1);
            if(format==PlayerPreferences.Format.CUSTOM)profile=profile.withBox(HudProfile.Element.PLAY,PanelLayout.showBox(profile,HudProfile.Element.PLAY));
            profile=profile.withColor(HudProfile.Element.PLAY,true,0);
            var prefs=p.withProfile(profile);
            for(int w:new int[]{160,320,854,1920}){
                var placement=PanelLayout.place(profile,prefs.hudPosition(),w,Math.max(90,w/2));
                Canvas c=new Canvas();renderer.draw(c,placement,view,prefs,true,true,false,-1,-1);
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
        Canvas c=new Canvas();var place=PanelLayout.place(p.profile(),p.hudPosition(),320,180);
        long start=System.nanoTime();
        for(int i=0;i<10000;i++){c.clear();renderer.draw(c,place,view,p,false,false,false,-1,-1);}
        require(c.depth==0,"render stack leaks");
        System.out.printf("PASS shared HUD drawing (5 formats, 4 viewport sizes, 10k recording renders %.1f ms)%n",(System.nanoTime()-start)/1e6);
    }
    private static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private static final class Canvas implements HudCanvas{
        int depth;
        final java.util.List<String> texts=new java.util.ArrayList<>();
        final java.util.List<PanelLayout.Rect> fills=new java.util.ArrayList<>();
        void clear(){texts.clear();fills.clear();}
        public void push(){depth++;}public void pop(){depth--;require(depth>=0,"negative stack depth");}
        public void translate(float x,float y){}public void scale(float s){}
        public void fill(int x,int y,int r,int b,int c){fills.add(new PanelLayout.Rect(x,y,r-x,b-y));}
        public void text(String s,int x,int y,int c){texts.add(s);}public void centered(String s,int x,int y,int c){texts.add(s);}
        public int width(String s){return s.length()*6;}public int lineHeight(){return 9;}public Object fontIdentity(){return Canvas.class;}
        public boolean cover(String uri,int x,int y,int size){return false;}public String keyLabel(String a){return "K";}
    }
}
