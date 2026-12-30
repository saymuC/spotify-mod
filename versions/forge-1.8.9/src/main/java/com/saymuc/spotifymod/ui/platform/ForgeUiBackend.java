package com.saymuc.spotifymod.ui.platform;

import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.*;
import com.saymuc.spotifymod.ui.typography.SharedFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;

/** LWJGL 2 backend. Logical cuts are converted to bottom-left framebuffer pixels. */
public final class ForgeUiBackend implements UiRenderBackend, AutoCloseable {
    private final Minecraft mc;
    private final ResourceLocation font;
    private final Map<String,ResourceLocation> images;
    private final boolean nativeControls;
    private final ClipTransform transform=new ClipTransform();
    private final Deque<Rect> clips=new ArrayDeque<>();
    private final boolean previousScissor;
    private final Rect previousBox;
    private final int scaleFactor;
    private static final ThreadLocal<IntBuffer> INTS=ThreadLocal.withInitial(()->BufferUtils.createIntBuffer(16));
    private static final ThreadLocal<FloatBuffer> FLOATS=ThreadLocal.withInitial(()->BufferUtils.createFloatBuffer(16));
    private final boolean oldBlend,oldTexture,oldAlpha;
    private final int oldTextureId,srcRgb,dstRgb,srcAlpha,dstAlpha;
    private final float oldR,oldG,oldB,oldA;
    public ForgeUiBackend(Minecraft mc,ResourceLocation font,Map<String,ResourceLocation> images){
        this(mc,font,images,false);
    }
    public ForgeUiBackend(Minecraft mc,ResourceLocation font,Map<String,ResourceLocation> images,boolean nativeControls){
        this.mc=mc;this.font=font;this.images=images;this.nativeControls=nativeControls;
        scaleFactor=new ScaledResolution(mc).getScaleFactor();
        previousScissor=GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        IntBuffer box=INTS.get();box.clear();GL11.glGetInteger(GL11.GL_SCISSOR_BOX,box);
        previousBox=new Rect(box.get(0),box.get(1),box.get(2),box.get(3));
        oldBlend=GL11.glIsEnabled(GL11.GL_BLEND);oldTexture=GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        oldAlpha=GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        oldTextureId=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        srcRgb=GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);dstRgb=GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        srcAlpha=GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);dstAlpha=GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        FloatBuffer color=FLOATS.get();color.clear();GL11.glGetFloat(GL11.GL_CURRENT_COLOR,color);
        oldR=color.get(0);oldG=color.get(1);oldB=color.get(2);oldA=color.get(3);
    }
    @Override public boolean nativeControls(){return nativeControls;}
    private String literal(String text){return text.replace('§','?');}
    @Override public boolean nativeButton(Rect b,String label,boolean active,boolean highlight,boolean selected){
        if(!nativeControls)return false;
        if(b.empty())return true;
        String text=com.saymuc.spotifymod.ui.typography.TextFlow.fit(literal(label),Math.max(0,b.width-6),mc.fontRendererObj::getStringWidth);
        // The vanilla 1.8.9 button atlas is 200x20; tile its middle for wide form controls.
        int h=Math.min(20,b.height),y=b.y+(b.height-h)/2;
        int state=!active?0:highlight||selected?2:1,sy=46+state*20+(20-h)/2;
        GlStateManager.enableTexture2D();GlStateManager.enableBlend();GlStateManager.color(1,1,1,1);
        mc.getTextureManager().bindTexture(new ResourceLocation("textures/gui/widgets.png"));
        int edge=Math.min(2,b.width/2);
        if(edge>0)Gui.drawModalRectWithCustomSizedTexture(b.x,y,0,sy,edge,h,256,256);
        for(int x=edge;x<b.width-edge;){
            int part=Math.min(196,b.width-edge-x);
            Gui.drawModalRectWithCustomSizedTexture(b.x+x,y,2,sy,part,h,256,256);x+=part;
        }
        if(edge>0)Gui.drawModalRectWithCustomSizedTexture(b.right()-edge,y,200-edge,sy,edge,h,256,256);
        int color=!active?0xffa0a0a0:highlight||selected?0xffffffA0:0xffe0e0e0;
        mc.fontRendererObj.drawStringWithShadow(text,b.x+(b.width-mc.fontRendererObj.getStringWidth(text))/2f,
            y+(h-mc.fontRendererObj.FONT_HEIGHT)/2f,color);
        return true;
    }
    public void pushTransform(){transform.push();GlStateManager.pushMatrix();}
    public void popTransform(){GlStateManager.popMatrix();transform.pop();}
    public void translate(float x,float y){transform.translate(x,y);GlStateManager.translate(x,y,0);}
    public void scale(float s){transform.scale(s);GlStateManager.scale(s,s,1);}
    public void rect(Rect r,int c){if(!r.empty()&&(c>>>24)!=0)Gui.drawRect(r.x,r.y,r.right(),r.bottom(),c);}
    public void roundedRect(Rect r,int radius,int color){ShapeRenderer.rounded(this,r,radius,color);}
    public void gradient(Rect r,int a,int b){
        if(r.empty())return;
        // Same top/bottom ARGB interpolation at each logical scanline.
        for(int y=0;y<r.height;y++)rect(new Rect(r.x,r.y+y,r.width,1),ShapeRenderer.blend(a,b,r.height==1?0:y/(double)(r.height-1)));
    }
    public void text(String text,int x,int y,TextStyle style){
        if(text.isEmpty())return;
        if(nativeControls){mc.fontRendererObj.drawString(literal(text),x,y,style.color);return;}
        GlStateManager.enableTexture2D();GlStateManager.enableBlend();GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770,771,1,0);
        GlStateManager.color(1,1,1,1);
        mc.getTextureManager().bindTexture(font);
        Tessellator tess=Tessellator.getInstance();WorldRenderer wr=tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS,DefaultVertexFormats.POSITION_TEX_COLOR);
        SharedFont.draw(text,x,y,style,(glyph,gx,gy,size,color)->{
            double u=SharedFont.sourceX(glyph)/(double)SharedFont.WIDTH,v=SharedFont.sourceY(glyph)/(double)SharedFont.HEIGHT;
            double u2=u+SharedFont.CELL/(double)SharedFont.WIDTH,v2=v+SharedFont.CELL/(double)SharedFont.HEIGHT;
            int red=color>>>16&255,green=color>>>8&255,blue=color&255,alpha=color>>>24;
            wr.pos(gx,gy+size,0).tex(u,v2).color(red,green,blue,alpha).endVertex();
            wr.pos(gx+size,gy+size,0).tex(u2,v2).color(red,green,blue,alpha).endVertex();
            wr.pos(gx+size,gy,0).tex(u2,v).color(red,green,blue,alpha).endVertex();
            wr.pos(gx,gy,0).tex(u,v).color(red,green,blue,alpha).endVertex();
        });
        tess.draw();GlStateManager.disableBlend();
    }
    public int textWidth(String text,TextStyle style){return nativeControls?mc.fontRendererObj.getStringWidth(literal(text)):SharedFont.width(text,style);}
    public int lineHeight(TextStyle style){return nativeControls?mc.fontRendererObj.FONT_HEIGHT:SharedFont.lineHeight(style);}
    public void image(String key,Rect r){
        ResourceLocation id=images.get(key);if(id==null||r.empty())return;
        GlStateManager.enableTexture2D();GlStateManager.color(1,1,1,1);
        mc.getTextureManager().bindTexture(id);
        Gui.drawModalRectWithCustomSizedTexture(r.x,r.y,0,0,r.width,r.height,r.width,r.height);
    }
    public void pushClip(Rect r){
        Rect box=transform.framebuffer(r,mc.displayWidth,mc.displayHeight,scaleFactor);
        if(!clips.isEmpty())box=box.intersect(clips.peek());
        else if(previousScissor)box=box.intersect(previousBox);
        clips.push(box);apply(box);
    }
    public void popClip(){clips.pop();if(clips.isEmpty())restore();else apply(clips.peek());}
    private void apply(Rect r){GL11.glEnable(GL11.GL_SCISSOR_TEST);GL11.glScissor(r.x,r.y,r.width,r.height);}
    private void restore(){GL11.glScissor(previousBox.x,previousBox.y,previousBox.width,previousBox.height);if(!previousScissor)GL11.glDisable(GL11.GL_SCISSOR_TEST);}
    @Override public void close(){
        clips.clear();restore();
        GlStateManager.tryBlendFuncSeparate(srcRgb,dstRgb,srcAlpha,dstAlpha);
        if(oldBlend)GlStateManager.enableBlend();else GlStateManager.disableBlend();
        if(oldTexture)GlStateManager.enableTexture2D();else GlStateManager.disableTexture2D();
        if(oldAlpha)GlStateManager.enableAlpha();else GlStateManager.disableAlpha();
        GlStateManager.bindTexture(oldTextureId);GlStateManager.color(oldR,oldG,oldB,oldA);
    }
}
