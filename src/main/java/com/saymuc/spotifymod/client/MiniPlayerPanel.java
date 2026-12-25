package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Fabric adapter: the same renderer and layout are used by the Forge port. */
final class MiniPlayerPanel {
    private final HudRenderer renderer=new HudRenderer();
    void draw(GuiGraphics g,PanelLayout.Placement p,SpotifyService s,PlayerPreferences prefs,
              boolean interactive,boolean preview,int x,int y){
        draw(g,p,s,prefs,interactive,preview,false,x,y);
    }
    void draw(GuiGraphics g,PanelLayout.Placement p,SpotifyService s,PlayerPreferences prefs,
              boolean interactive,boolean preview,boolean pencil,int x,int y){
        renderer.draw(new Canvas(g,Minecraft.getInstance().font),p,
                new HudRenderer.View(s.viewState(),s.lyrics(),s.viewPositionMs(),s.isConnected()),
                prefs,interactive,preview,pencil,x,y);
    }
    static void fitted(GuiGraphics g,Font font,String value,PanelLayout.Rect rect,int color,float maxScale){
        HudRenderer.fitted(new Canvas(g,font),value,rect,color,maxScale);
    }
    private record Canvas(GuiGraphics g,Font font) implements HudCanvas {
        public void push(){g.pose().pushMatrix();}
        public void pop(){g.pose().popMatrix();}
        public void translate(float x,float y){g.pose().translate(x,y);}
        public void scale(float s){g.pose().scale(s);}
        public void fill(int x,int y,int r,int b,int c){g.fill(x,y,r,b,c);}
        public void text(String s,int x,int y,int c){g.drawString(font,s,x,y,c,false);}
        public void centered(String s,int x,int y,int c){g.drawCenteredString(font,s,x,y,c);}
        public int width(String s){return font.width(s);}
        public int lineHeight(){return font.lineHeight;}
        public Object fontIdentity(){return font;}
        public boolean cover(String uri,int x,int y,int size){
            var id=CoverTextures.get(uri);
            if(id==null)return false;
            g.blit(id,x,y,x+size,y+size,0f,1f,0f,1f);
            return true;
        }
        public String keyLabel(String name){return SpotifyKeys.shortLabel(SpotifyKeys.Action.valueOf(name));}
    }
}
