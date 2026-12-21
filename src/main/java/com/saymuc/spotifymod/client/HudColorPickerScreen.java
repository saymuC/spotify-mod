package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.function.IntConsumer;

/** Classic honeycomb, hue slider and saturation/value square with exact HEX entry. */
final class HudColorPickerScreen extends Screen {
    private final Screen parent;
    private final IntConsumer apply;
    private double hue,saturation,value;
    private EditBox hex;
    private boolean refreshing;
    private int x,y,size,hueX,gridX,gridY,radius,drag;
    private java.util.List<ColorPickerModel.Cell> cells=java.util.List.of();
    HudColorPickerScreen(Screen parent,String label,int color,IntConsumer apply){
        super(Component.literal(label));this.parent=parent;this.apply=apply;setRgb(color);
    }
    private int color(){return ColorPickerModel.rgb(hue,saturation,value);}
    private void setRgb(int rgb){float[] h=ColorPickerModel.hsv(rgb);hue=h[0];saturation=h[1];value=h[2];}
    @Override protected void init(){
        size=Math.max(45,Math.min(122,Math.min((width-70)/2,height-83)));
        int combined=size+18+Math.min(120,size+14);x=(width-combined)/2;y=29;hueX=x+size+5;
        gridX=hueX+15+(combined-size-18)/2;gridY=y+size/2-3;radius=Math.max(3,Math.min(9,size/14));cells=ColorPickerModel.cells(radius);
        hex=new EditBox(font,x,y+size+9,82,19,Component.literal("HEX"));hex.setMaxLength(7);
        hex.setValue(HudProfile.Colors.hex(color()));
        hex.setResponder(s->{if(refreshing)return;Integer n=HudProfile.Colors.parse(s);if(n!=null){setRgb(n);apply.accept(n);}});
        addRenderableWidget(hex);
        addRenderableWidget(Button.builder(Component.literal("Concluir"),b->onClose()).bounds(x+size+20,y+size+9,Math.max(50,combined-size-20),19).build());
    }
    private void update(){
        int c=color();apply.accept(c);refreshing=true;hex.setValue(HudProfile.Colors.hex(c));refreshing=false;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        g.fill(0,0,width,height,0xF0151A20);g.drawCenteredString(font,title,width/2,7,0xFFFFFFFF);
        for(int i=0;i<size;i+=2){int right=Math.min(size,i+2);
            g.fillGradient(x+i,y,x+right,y+size,ColorPickerModel.rgb(hue,i/(double)Math.max(1,size-2),1),0xFF000000);
            g.fill(hueX,y+i,hueX+10,y+right,ColorPickerModel.rgb(i/(double)size,1,1));
        }
        int cx=x+(int)Math.round(saturation*(size-1)),cy=y+(int)Math.round((1-value)*(size-1));
        g.fill(cx-3,cy-1,cx+4,cy+2,0xFFFFFFFF);g.fill(cx-1,cy-3,cx+2,cy+4,0xFF000000);
        int hy=y+(int)Math.round(hue*(size-1));g.fill(hueX-1,hy,hueX+11,hy+2,0xFFFFFFFF);
        for(var cell:cells)drawHex(g,gridX+cell.x(),gridY+cell.y(),radius,cell.color());
        int grayY=y+size-8;for(int i=0;i<6;i++){
            int c=ColorPickerModel.rgb(0,0,i/5.0);g.fill(gridX-30+i*10,grayY,gridX-21+i*10,grayY+8,c);
        }
        if(size>87)g.fill(x+87,y+size+9,x+size,y+size+28,color());
        super.render(g,mx,my,dt);
    }
    private static void drawHex(GuiGraphics g,int x,int y,int r,int color){
        int h=(int)(r*.866);for(int dy=-h;dy<=h;dy++){
            int w=(int)Math.floor(r-Math.abs(dy)/Math.sqrt(3));
            g.fill(x-w,y+dy,x+w+1,y+dy+1,color);
        }
    }
    private void pick(double mx,double my){
        if(drag==1){saturation=ColorPickerModel.clamp((mx-x)/(size-1));value=1-ColorPickerModel.clamp((my-y)/(size-1));}
        else if(drag==2)hue=Math.min(.999999,ColorPickerModel.clamp((my-y)/(size-1)));
        update();
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){
        if(super.mouseClicked(e,doubleClick))return true;if(e.button()!=0)return false;
        double mx=e.x(),my=e.y();
        if(mx>=x&&mx<x+size&&my>=y&&my<y+size){drag=1;pick(mx,my);return true;}
        if(mx>=hueX-2&&mx<hueX+12&&my>=y&&my<y+size){drag=2;pick(mx,my);return true;}
        int grayY=y+size-8;
        if(my>=grayY&&my<grayY+8&&mx>=gridX-30&&mx<gridX+30){
            setRgb(ColorPickerModel.rgb(0,0,(int)((mx-gridX+30)/10)/5.0));update();return true;
        }
        for(var cell:cells){
            if(ColorPickerModel.hit((int)(mx-gridX-cell.x()),(int)(my-gridY-cell.y()),radius)){
                setRgb(cell.color());update();return true;
            }
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){if(drag!=0&&e.button()==0){pick(e.x(),e.y());return true;}return super.mouseDragged(e,dx,dy);}
    @Override public boolean mouseReleased(MouseButtonEvent e){if(drag!=0){drag=0;return true;}return super.mouseReleased(e);}
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public boolean isPauseScreen(){return false;}
}
