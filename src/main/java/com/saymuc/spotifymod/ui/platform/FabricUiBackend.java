package com.saymuc.spotifymod.ui.platform;

import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.*;
import com.saymuc.spotifymod.ui.typography.SharedFont;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import java.util.Map;

/** Modern submission pipeline; all textures are prepared by the host before drawing. */
public final class FabricUiBackend implements UiRenderBackend {
    private final GuiGraphics g;
    private final Identifier font;
    private final Map<String,Identifier> images;
    public FabricUiBackend(GuiGraphics g,Identifier font,Map<String,Identifier> images){this.g=g;this.font=font;this.images=images;}
    public void pushTransform(){g.pose().pushMatrix();}
    public void popTransform(){g.pose().popMatrix();}
    public void translate(float x,float y){g.pose().translate(x,y);}
    public void scale(float s){g.pose().scale(s);}
    public void rect(Rect r,int color){if(!r.empty()&&(color>>>24)!=0)g.fill(r.x,r.y,r.right(),r.bottom(),color);}
    public void roundedRect(Rect r,int radius,int color){ShapeRenderer.rounded(this,r,radius,color);}
    public void gradient(Rect r,int a,int b){if(!r.empty())g.fillGradient(r.x,r.y,r.right(),r.bottom(),a,b);}
    public void text(String text,int x,int y,TextStyle style){
        SharedFont.draw(text,x,y,style,(glyph,gx,gy,size,color)->g.blit(RenderPipelines.GUI_TEXTURED,font,gx,gy,
                SharedFont.sourceX(glyph),SharedFont.sourceY(glyph),size,size,SharedFont.CELL,SharedFont.CELL,
                SharedFont.WIDTH,SharedFont.HEIGHT,color));
    }
    public int textWidth(String text,TextStyle style){return SharedFont.width(text,style);}
    public int lineHeight(TextStyle style){return SharedFont.lineHeight(style);}
    public void image(String key,Rect r){Identifier id=images.get(key);if(id!=null&&!r.empty())g.blit(id,r.x,r.y,r.right(),r.bottom(),0f,1f,0f,1f);}
    public void pushClip(Rect r){g.enableScissor(r.x,r.y,r.right(),r.bottom());}
    public void popClip(){g.disableScissor();}
}
