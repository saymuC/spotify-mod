package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import java.util.List;
import java.util.function.IntConsumer;

/** Floating two-panel palette; the editor remains mounted and previews every pointer update. */
final class HudColorPopup {
    private final IntConsumer apply;
    private double hue,saturation,value;
    private final int x,y,size,hueX,gridX,gridY,radius,left,right,bottom;
    private final List<ColorPickerModel.Cell> cells;
    private int drag;
    HudColorPopup(int width,int anchorX,int anchorY,int maxSize,int rgb,IntConsumer apply){
        this.apply=apply;setRgb(rgb);
        size=Math.max(28,Math.min(maxSize,Math.min((width-44)/2,anchorY-23)));
        int total=size*2+33;left=Math.max(3,Math.min(width-total-3,anchorX-total+35));right=left+total;
        y=Math.max(4,anchorY-size-12);x=left+5;hueX=x+size+4;gridX=hueX+19+size/2;gridY=y+size/2-4;
        radius=Math.max(2,Math.min(8,size/14));cells=ColorPickerModel.cells(radius);bottom=y+size+5;
    }
    int top(){return y-5;}
    double[] square(){return new double[]{x+size*.7,y+size*.6};}
    private int color(){return ColorPickerModel.rgb(hue,saturation,value);}
    private void setRgb(int rgb){float[] h=ColorPickerModel.hsv(rgb);hue=h[0];saturation=h[1];value=h[2];}
    void draw(GuiGraphics g){
        g.nextStratum();
        g.fill(left,y-5,hueX+15,bottom,0xFF334449);g.fill(left+1,y-4,hueX+14,bottom-1,0xFF182329);
        g.fill(hueX+18,y-5,right,bottom,0xFF334449);g.fill(hueX+19,y-4,right-1,bottom-1,0xFF182329);
        for(int i=0;i<size;i+=2){int end=Math.min(size,i+2);
            g.fillGradient(x+i,y,x+end,y+size,ColorPickerModel.rgb(hue,i/(double)Math.max(1,size-2),1),0xFF000000);
            g.fill(hueX,y+i,hueX+10,y+end,ColorPickerModel.rgb(i/(double)size,1,1));
        }
        int cx=x+(int)Math.round(saturation*(size-1)),cy=y+(int)Math.round((1-value)*(size-1));
        g.fill(cx-3,cy-1,cx+4,cy+2,0xFFFFFFFF);g.fill(cx-1,cy-3,cx+2,cy+4,0xFF000000);
        int hy=y+(int)Math.round(hue*(size-1));g.fill(hueX-1,hy,hueX+11,hy+2,0xFFFFFFFF);
        for(var cell:cells){
            int h=(int)(radius*.866);for(int dy=-h;dy<=h;dy++){
                int w=(int)Math.floor(radius-Math.abs(dy)/Math.sqrt(3));
                g.fill(gridX+cell.x()-w,gridY+cell.y()+dy,gridX+cell.x()+w+1,gridY+cell.y()+dy+1,cell.color());
            }
        }
        int step=Math.max(3,Math.min(10,size/7));
        for(int i=0;i<6;i++)g.fill(gridX-3*step+i*step,y+size-7,gridX-3*step+(i+1)*step-1,y+size,ColorPickerModel.rgb(0,0,i/5.0));
    }
    boolean contains(double mx,double my){return mx>=left&&mx<right&&my>=y-5&&my<bottom;}
    boolean click(double mx,double my){
        if(!contains(mx,my))return false;
        if(mx>=x&&mx<x+size&&my>=y&&my<y+size){drag=1;pick(mx,my);return true;}
        if(mx>=hueX-2&&mx<hueX+12&&my>=y&&my<y+size){drag=2;pick(mx,my);return true;}
        int step=Math.max(3,Math.min(10,size/7));
        if(my>=y+size-7&&my<y+size&&mx>=gridX-3*step&&mx<gridX+3*step){
            setRgb(ColorPickerModel.rgb(0,0,(int)((mx-gridX+3*step)/step)/5.0));apply.accept(color());return true;
        }
        for(var cell:cells)if(ColorPickerModel.hit((int)(mx-gridX-cell.x()),(int)(my-gridY-cell.y()),radius)){
            setRgb(cell.color());apply.accept(color());return true;
        }
        return true;
    }
    private void pick(double mx,double my){
        if(drag==1){saturation=ColorPickerModel.clamp((mx-x)/(size-1));value=1-ColorPickerModel.clamp((my-y)/(size-1));}
        else hue=Math.min(.999999,ColorPickerModel.clamp((my-y)/(size-1)));
        apply.accept(color());
    }
    boolean drag(double mx,double my){if(drag==0)return false;pick(mx,my);return true;}
    boolean release(){boolean was=drag!=0;drag=0;return was;}
}
