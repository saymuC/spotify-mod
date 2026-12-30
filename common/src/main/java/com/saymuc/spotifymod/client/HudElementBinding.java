package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.screens.hud.HudElementView;
import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import static com.saymuc.spotifymod.ui.screens.hud.HudElementView.Action;

/** A gesture edits an immutable draft; only release persists the final value. */
final class HudElementBinding implements HudElementView.Actions {
    private final PreferencesStore store;
    private final Consumer<Action> navigate;
    private final HudAppearanceBinding painter;
    private PlayerPreferences base,draft;
    private PanelLayout.Placement placement;
    private HudProfile.Element target;
    private double startX,startY,lastX,lastY;
    private boolean resize;
    HudElementBinding(PreferencesStore store,Consumer<Action> navigate,Function<String,String> labels){
        this.store=store;this.navigate=navigate;
        painter=new HudAppearanceBinding(store,a->{},()->"",s->{},labels);
    }
    private static HudProfile.Element element(String id){return id.isEmpty()?null:HudProfile.Element.valueOf(id);}
    public HudElementView.State state(){
        var p=store.get();var profile=p.profile();var s=new HudElementView.State();
        s.custom=profile.format()==PlayerPreferences.Format.CUSTOM;
        s.canvasWidth=profile.canvas().width();s.canvasHeight=profile.canvas().height();
        s.positionX=p.hudPosition().x();s.positionY=p.hudPosition().y();
        s.panel=colors(profile,null);var list=new ArrayList<HudElementView.Element>();
        for(var e:HudProfile.Element.values()){
            var v=colors(profile,e);var box=PanelLayout.template(profile).box(e);
            v.id=e.name();v.name=e.label;v.visible=box.visible();v.text=e.hasText();v.shortcut=e.hasShortcut();
            v.shortcutShown=profile.shortcutLabel(e);v.x=box.x();v.y=box.y();v.w=box.w();v.h=box.h();
            v.alignment=box.alignment().label;v.textScale=box.textScale();list.add(v);
        }
        s.elements=java.util.List.copyOf(list);return s;
    }
    private static HudElementView.Element colors(HudProfile p,HudProfile.Element e){
        var v=new HudElementView.Element();var palette=p.palette();
        int fg=e==null?palette.accent:switch(e){
            case COVER,ARTIST,LYRICS -> palette.muted;
            case PROGRESS -> palette.accent;
            case INDICATOR -> PlayingIndicator.GREEN;
            default -> palette.text;
        };
        int bg=e==null?palette.background:switch(e){
            case TITLE,ARTIST,LYRICS,INDICATOR -> palette.background;
            default -> palette.surface;
        };
        int resolved=p.colors().resolve(e,true,bg);
        v.foreground=HudProfile.Colors.hex(p.colors().resolve(e,false,fg));v.background=HudProfile.Colors.hex(resolved);v.transparent=resolved==0;
        return v;
    }
    public String perform(String id,Action action,String value,double delta){
        if(action==Action.CLASSIC||action==Action.CLOSE){cancel();navigate.accept(action);return "";}
        var e=element(id);
        if((action==Action.FOREGROUND||action==Action.BACKGROUND)&&HudProfile.Colors.parse(value)==null)return "HEX inválido. Use #RRGGBB.";
        store.update(p->change(p,e,action,value,delta));return "";
    }
    private static PlayerPreferences change(PlayerPreferences p,HudProfile.Element e,Action a,String value,double d){
        var h=p.profile();var b=e==null?null:PanelLayout.template(h).box(e);
        var pos=p.hudPosition();
        switch(a){
            case POSITION_X: return p.withPosition(true,new PlayerPreferences.Position(pos.x()+d,pos.y()));
            case POSITION_Y: return p.withPosition(true,new PlayerPreferences.Position(pos.x(),pos.y()+d));
            case CANVAS_WIDTH: return p.withProfile(h.withCanvas(h.canvas().width()+(int)d,h.canvas().height()));
            case CANVAS_HEIGHT: return p.withProfile(h.withCanvas(h.canvas().width(),h.canvas().height()+(int)d));
            case FOREGROUND: return p.withProfile(h.withColor(e,false,HudProfile.Colors.parse(value)));
            case BACKGROUND: return p.withProfile(h.withColor(e,true,HudProfile.Colors.parse(value)));
            case CLEAR_FOREGROUND: return p.withProfile(h.withColor(e,false,null));
            case CLEAR_BACKGROUND: return p.withProfile(h.withColor(e,true,null));
            case TRANSPARENT: return p.withProfile(h.withColor(e,true,0));
            default: break;
        }
        if(b==null)return p;
        return p.withProfile(switch(a){
            case VISIBILITY -> h.withBox(e,b.visible()?b.shown(false):PanelLayout.showBox(h,e));
            case ALIGN -> h.withBox(e,b.withAlignment(b.alignment().next()));
            case TEXT_SIZE -> PanelLayout.resizeText(h,e,d);
            case SHORTCUT -> h.withShortcutLabel(e,!h.shortcutLabel(e));
            case MOVE_X -> h.withBox(e,PanelLayout.fitBox(h,e,b.move(b.x()+d,b.y())));
            case MOVE_Y -> h.withBox(e,PanelLayout.fitBox(h,e,b.move(b.x(),b.y()+d)));
            case WIDTH -> h.withBox(e,PanelLayout.fitBox(h,e,b.resize(b.w()+d,b.h())));
            case HEIGHT -> h.withBox(e,PanelLayout.fitBox(h,e,b.resize(b.w(),b.h()+d)));
            default -> h;
        });
    }
    public void preview(UiRenderBackend backend,Rect area,String selected){
        if(area.empty())return;
        var p=draft==null?store.get():draft;
        painter.preview(backend,area,p,p.hudPosition());
        var place=PanelLayout.place(p.profile(),p.hudPosition(),area.width,area.height);
        var e=element(selected);var b=e==null?new PanelLayout.Rect(0,0,place.template().width(),place.template().height()):place.template().rect(e);
        int x=area.x+(int)Math.round(place.x()+b.x()*place.scale()),y=area.y+(int)Math.round(place.y()+b.y()*place.scale());
        int w=Math.max(1,(int)Math.round(b.w()*place.scale())),h=Math.max(1,(int)Math.round(b.h()*place.scale()));
        int c=0xff65d6a4;
        backend.rect(new Rect(x,y,w,1),c);backend.rect(new Rect(x,y+h-1,w,1),c);
        backend.rect(new Rect(x,y,1,h),c);backend.rect(new Rect(x+w-1,y,1,h),c);
        if(e!=null)backend.rect(new Rect(x+Math.max(0,w-3),y+Math.max(0,h-3),Math.min(3,w),Math.min(3,h)),c);
    }
    public String begin(Rect area,double x,double y){
        cancel();if(area.empty())return null;
        var p=store.get();var place=PanelLayout.place(p.profile(),p.hudPosition(),area.width,area.height);
        double px=x-area.x,py=y-area.y;
        if(!place.contains(px,py))return null;
        double lx=place.localX(px),ly=place.localY(py);
        target=place.template().elementAt(lx,ly);
        if(target!=null){
            var r=place.template().rect(target);
            resize=lx>=r.x()+r.w()-Math.min(5,r.w()/2.0)&&ly>=r.y()+r.h()-Math.min(5,r.h()/2.0);
        }
        base=p;draft=p;placement=place;startX=lastX=x;startY=lastY=y;
        return target==null?"":target.name();
    }
    public void drag(double x,double y){
        if(base==null||x==lastX&&y==lastY)return;
        lastX=x;lastY=y;
        double dx=x-startX,dy=y-startY;
        if(dx==0&&dy==0){draft=base;return;}
        if(target==null){
            draft=base.withPosition(true,placement.positionAt(placement.x()+dx,placement.y()+dy,base.hudPosition()));return;
        }
        var profile=base.profile();var box=placement.template().box(target);
        double rx=dx/(placement.scale()*placement.template().width()),ry=dy/(placement.scale()*(placement.template().height()-PanelLayout.HEADER));
        var next=resize?box.resize(box.w()+rx,box.h()+ry):box.move(box.x()+rx,box.y()+ry);
        draft=base.withProfile(profile.withBox(target,PanelLayout.fitBox(profile,target,next)));
    }
    public void end(double x,double y){
        if(base==null)return;
        drag(x,y);var original=base;var edited=draft;boolean panel=target==null;cancel();
        if(original.equals(edited))return;
        store.update(p->{
            if(!p.profile().equals(original.profile()))return p;
            if(panel)return p.hudPosition().equals(original.hudPosition())?p.withPosition(true,edited.hudPosition()):p;
            return p.withProfile(edited.profile());
        });
    }
    public void cancel(){base=draft=null;placement=null;target=null;resize=false;}
}
