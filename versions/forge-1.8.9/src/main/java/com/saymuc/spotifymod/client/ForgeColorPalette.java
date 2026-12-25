package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import java.util.List;

/** Two small cached textures: no hundreds of drawRect calls per editor frame. */
final class ForgeColorPalette implements AutoCloseable {
    static final List<ColorPickerModel.Cell> CELLS=ColorPickerModel.cells(8);
    private static final int N=100;
    private ResourceLocation hexId,squareId;
    private DynamicTexture square;
    private double lastHue=-1;
    void draw(int x,int y,double hue){
        var manager=Minecraft.getMinecraft().getTextureManager();
        if(hexId==null){
            var hex=new DynamicTexture(N,N);int[] data=hex.getTextureData();java.util.Arrays.fill(data,0xFF20262B);
            for(var cell:CELLS){int cx=50+cell.x(),cy=50+cell.y();
                for(int a=-8;a<=8;a++)for(int b=-8;b<=8;b++)if(ColorPickerModel.hit(a,b,8)){
                    int px=cx+a,py=cy+b;if(px>=0&&px<N&&py>=0&&py<N)data[py*N+px]=cell.color();
                }
            }
            hex.updateDynamicTexture();hexId=manager.getDynamicTextureLocation("spotify_hex",hex);
            square=new DynamicTexture(N,N);squareId=manager.getDynamicTextureLocation("spotify_hsv",square);
        }
        if(hue!=lastHue){
            int[] data=square.getTextureData();java.util.Arrays.fill(data,0xFF20262B);
            for(int py=4;py<96;py++)for(int px=4;px<96;px++)data[py*N+px]=ColorPickerModel.rgb(hue,(px-4)/91.0,1-(py-4)/91.0);
            square.updateDynamicTexture();lastHue=hue;
        }
        GlStateManager.enableTexture2D();GlStateManager.color(1,1,1,1);
        manager.bindTexture(hexId);Gui.drawModalRectWithCustomSizedTexture(x,y,0,0,N,N,N,N);
        manager.bindTexture(squareId);Gui.drawModalRectWithCustomSizedTexture(x+104,y,0,0,N,N,N,N);
    }
    public void close(){
        var manager=Minecraft.getMinecraft().getTextureManager();
        if(hexId!=null)manager.deleteTexture(hexId);if(squareId!=null)manager.deleteTexture(squareId);
        hexId=squareId=null;square=null;lastHue=-1;
    }
}
