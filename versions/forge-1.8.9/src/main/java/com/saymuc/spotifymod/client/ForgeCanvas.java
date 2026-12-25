package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/** LWJGL 2 adapter. No network, file I/O or texture allocation in the render path. */
final class ForgeCanvas implements HudCanvas {
    static final ForgeCanvas INSTANCE=new ForgeCanvas();
    private Minecraft mc(){return Minecraft.getMinecraft();}
    public void push(){GlStateManager.pushMatrix();}
    public void pop(){GlStateManager.popMatrix();}
    public void translate(float x,float y){GlStateManager.translate(x,y,0);}
    public void scale(float s){GlStateManager.scale(s,s,1);}
    public void fill(int x,int y,int r,int b,int color){if((color>>>24)!=0)Gui.drawRect(x,y,r,b,color);}
    public void text(String s,int x,int y,int c){mc().fontRendererObj.drawString(s,x,y,c);}
    public void centered(String s,int x,int y,int c){mc().fontRendererObj.drawStringWithShadow(s,x-width(s)/2f,y,c);}
    public int width(String s){return mc().fontRendererObj.getStringWidth(s);}
    public int lineHeight(){return mc().fontRendererObj.FONT_HEIGHT;}
    public Object fontIdentity(){return mc().fontRendererObj;}
    public boolean cover(String uri,int x,int y,int size){
        ResourceLocation texture=ForgeCovers.get(uri);
        if(texture==null)return false;
        GlStateManager.enableTexture2D();GlStateManager.color(1,1,1,1);
        mc().getTextureManager().bindTexture(texture);
        Gui.drawModalRectWithCustomSizedTexture(x,y,0,0,size,size,size,size);
        return true;
    }
    public String keyLabel(String name){return ForgeKeys.label(ForgeKeys.Action.valueOf(name));}
}
