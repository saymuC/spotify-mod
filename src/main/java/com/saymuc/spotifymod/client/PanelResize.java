package com.saymuc.spotifymod.client;

/** Aspect-preserving outer resize, anchored to the opposite edge and bounded by the viewport. */
final class PanelResize {
    record Result(double scale,PlayerPreferences.Position position) {}
    private final PanelLayout.Placement initial;
    private final double startX,startY;
    private final int horizontal,vertical;
    private final PlayerPreferences.Position fallback;
    private Result result;
    PanelResize(PanelLayout.Placement p,double x,double y,PlayerPreferences.Position pos) {
        initial=p;startX=x;startY=y;fallback=pos;
        double lx=p.localX(x),ly=p.localY(y);
        horizontal=lx<3?-1:lx>=p.template().width()-3?1:0;
        vertical=ly<3?-1:ly>=p.template().height()-3?1:0;
        result=new Result(p.scale(),pos);
    }
    Result result(){return result;}
    void drag(double x,double y,int width,int height) {
        int w=initial.template().width(),h=initial.template().height();
        double dx=horizontal*(x-startX)/w,dy=vertical*(y-startY)/h;
        double delta=horizontal==0?dy:vertical==0?dx:Math.abs(dx)>=Math.abs(dy)?dx:dy;
        double scale=HudProfile.bounded(initial.scale()+delta,HudProfile.MIN_SCALE,HudProfile.MAX_SCALE,initial.scale());
        var next=PanelLayout.place(initial.template(),scale,fallback,width,height);
        double left=initial.x()+(horizontal<0?(initial.scale()-next.scale())*w:horizontal==0?(initial.scale()-next.scale())*w/2:0);
        double top=initial.y()+(vertical<0?(initial.scale()-next.scale())*h:vertical==0?(initial.scale()-next.scale())*h/2:0);
        result=new Result(scale,next.positionAt(left,top,fallback));
    }
}
