package com.saymuc.spotifymod.client;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/** HSV conversion and classic hex cells, independent of Minecraft rendering. */
final class ColorPickerModel {
    record Cell(int x,int y,int color) {}
    static int rgb(double hue,double saturation,double value){
        return Color.HSBtoRGB((float)(hue-Math.floor(hue)),(float)clamp(saturation),(float)clamp(value));
    }
    static float[] hsv(int rgb){return Color.RGBtoHSB((rgb>>16)&255,(rgb>>8)&255,rgb&255,null);}
    static double clamp(double x){return Double.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
    static List<Cell> cells(int radius){
        var cells=new ArrayList<Cell>();
        int step=Math.max(3,radius);
        for(int q=-3;q<=3;q++)for(int r=-3;r<=3;r++){
            int distance=Math.max(Math.abs(q),Math.max(Math.abs(r),Math.abs(q+r)));if(distance>3)continue;
            int x=(int)Math.round(step*1.5*q),y=(int)Math.round(step*Math.sqrt(3)*(r+q/2.0));
            double angle=Math.atan2(y,x)/(2*Math.PI);
            cells.add(new Cell(x,y,rgb(angle,distance/3.0,1)));
        }
        return List.copyOf(cells);
    }
    static boolean hit(int dx,int dy,int radius){
        double ax=Math.abs(dx),ay=Math.abs(dy);
        return ax<=radius&&ay<=radius*.8661&&ax+ay/Math.sqrt(3)<=radius;
    }
}
