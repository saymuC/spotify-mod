package com.saymuc.spotifymod.ui;

import com.saymuc.spotifymod.ui.animation.Transition;
import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.*;
import com.saymuc.spotifymod.ui.input.UiKey;
import com.saymuc.spotifymod.ui.layout.*;
import com.saymuc.spotifymod.ui.render.*;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.*;

/** Dependency-free deterministic checks, compiled with --release 8. */
public final class UiCoreChecks {
    private static int checks;
    private static void check(boolean b, String message) {
        checks++; if (!b) throw new AssertionError(message);
    }
    private static void eq(Object expected, Object actual) { check(expected.equals(actual), expected + " != " + actual); }
    private static void fails(Runnable r) {
        try { r.run(); throw new AssertionError("expected rejection"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    public static void main(String[] args) {
        layout(); caching(); input(); text(); render(); motion(); contrast(); range(); roundTwo();
        System.out.println("PASS: " + checks + " shared UI core assertions (Java 8 bytecode target)");
    }
    private static void layout() {
        Flex root = new Flex(true, 4, 8);
        Label a = new Label("a", Label.Role.BODY), b = new Label("b", Label.Role.BODY);
        b.setWeight(2); root.add(a); root.add(b);
        root.layout(new Rect(0,0,100,40));
        eq(new Rect(4,4,28,32), a.bounds()); eq(new Rect(40,4,56,32), b.bounds());
        b.setVisible(false); root.layout(root.bounds()); eq(new Rect(4,4,92,32), a.bounds());
        b.setVisible(true); b.setWeight(1); root.layout(root.bounds()); eq(new Rect(4,4,42,32), a.bounds());
        fails(() -> root.add(a)); fails(() -> a.add(root));
        check(root.remove(b) && b.parent()==null, "detachment");
        root.layout(new Rect(0,0,3,3)); check(a.bounds().width >= 0, "small layouts");
        eq(new Rect(5,5,5,5), new Rect(0,0,10,10).intersect(new Rect(5,5,10,10)));
        for (int width : new int[]{854,1280,1366,1920,2560,3840}) {
            for (int gui=1; gui<=4; gui++) for (double scale : new double[]{.75,1,1.5}) {
                Viewport v = new Viewport(width/gui, 480/gui, scale);
                check(v.bounds.width*scale <= width/gui + .001, "fits GUI");
                check(Math.abs(v.logicalX(30)*scale-30)<.001, "input transform");
                root.layout(v.bounds); check(root.bounds().intersect(a.bounds()).equals(a.bounds()), "no overflow");
            }
        }
        eq(Viewport.Breakpoint.COMPACT,new Viewport(479,300,1).breakpoint());
        eq(Viewport.Breakpoint.INTERMEDIATE,new Viewport(480,300,1).breakpoint());
        eq(Viewport.Breakpoint.WIDE,new Viewport(760,300,1).breakpoint());
    }
    private static void caching() {
        final int[] counts={0,0};
        UiNode child=new UiNode() {
            protected void layoutChildren(){counts[0]++;}
            protected void draw(UiRenderBackend b,Theme t){}
        };
        UiNode sibling=new UiNode() {
            protected void layoutChildren(){counts[1]++;}
            protected void draw(UiRenderBackend b,Theme t){}
        };
        Flex root=new Flex(true,0,0); root.add(child); root.add(sibling);
        UiScene scene=new UiScene(root);
        scene.resize(200,100,1);
        FakeBackend backend=new FakeBackend();
        for(int i=0;i<100;i++) scene.render(backend,Theme.DEFAULT);
        eq(1,counts[0]); eq(1,counts[1]);
        child.invalidateLayout(); scene.render(backend,Theme.DEFAULT);
        eq(2,counts[0]); eq(1,counts[1]);
        scene.resize(300,100,1);
        eq(3,counts[0]); eq(2,counts[1]);
    }
    private static void input() {
        int[] count={0,0};
        Button a=new Button("a",Button.Kind.PRIMARY,()->count[0]++),
                b=new Button("b",Button.Kind.SECONDARY,()->count[1]++);
        Flex root=new Flex(true,0,0); root.add(a); root.add(b);
        UiScene s=new UiScene(root); s.resize(150,60,1.5);
        check(s.mouseDown(20,20,0)&&a.pressed()&&a.focused(),"capture");
        s.mouseDown(100,20,0); s.mouseUp(20,20,0); s.mouseUp(20,20,0);
        eq(1,count[0]); eq(0,count[1]);
        s.mouseDown(20,20,0); s.mouseUp(100,20,0); eq(1,count[0]);
        s.tab(false); check(b.focused(),"next focus"); s.enter(); eq(1,count[1]);
        s.tab(true); check(a.focused(),"previous focus");
        a.setLoading(true); check(s.enter()==false,"loading suppresses activation");
        s.tab(false); check(b.focused(),"skip disabled");
        s.mouseDown(100,20,0); root.remove(b); s.mouseUp(100,20,0);
        eq(1,count[1]); check(!b.pressed()&&!b.focused(),"removed capture cleared");
        a.setLoading(false); s.mouseDown(20,20,0); s.close(); s.mouseUp(20,20,0); eq(1,count[0]);
    }
    private static void text() {
        List<String> updates = new ArrayList<>();
        TextField t = new TextField(4,false, cp -> true, updates::add);
        t.setValue("é"); check(t.textInput(0x1f600),"supplementary Unicode");
        eq("é😀",t.value()); t.keyInput(UiKey.BACKSPACE,false,false); eq("é",t.value());
        check(!t.textInput(0xd800)&&!t.textInput('\n'),"invalid scalar/control");
        t.keyInput(UiKey.SELECT_ALL,false,true); t.textInput('x'); eq("x",t.value());
        t.setValue("1234"); check(!t.textInput('5'),"max length");
        t.keyInput(UiKey.SELECT_ALL,false,true);eq("1234",t.selectionForClipboard());
        check(t.paste("João"),"Unicode paste");eq("João",t.value());
        t.keyInput(UiKey.SELECT_ALL,false,true);check(t.cutSelection(),"cut");eq("",t.value());
        TextField pin=new TextField(6,true, cp -> cp>='0'&&cp<='9',v->{});
        pin.setValue("1234"); check(!pin.textInput('a'),"PIN filter");
        pin.keyInput(UiKey.SELECT_ALL,false,true);check(pin.selectionForClipboard()==null&&!pin.cutSelection(),"PIN never copied");
        check(!pin.paste("12a4"),"PIN paste validation");
        FakeBackend backend = new FakeBackend(); new UiScene(pin).close();
        pin.layout(new Rect(0,0,100,32)); pin.render(backend,Theme.DEFAULT,pin.bounds());
        check(backend.texts.contains("••••")&&!backend.texts.contains("1234"),"PIN masked before backend");
    }
    private static void render() {
        int[] calls={0};
        Flex root=new Flex(false,0,0);
        Button button=new Button("ok",Button.Kind.PRIMARY,()->calls[0]++);
        root.add(button);
        UiScene s=new UiScene(root); s.resize(320,180,1);
        FakeBackend backend=new FakeBackend();
        for(int i=0;i<100;i++) s.render(backend,Theme.DEFAULT);
        eq(0,calls[0]); eq(0,backend.clips.size()); eq(0,backend.depth);
        button.setVisible(false); backend.texts.clear(); s.render(backend,Theme.DEFAULT);
        check(backend.texts.isEmpty(),"hidden not painted");
        UiNode exploding=new UiNode(){protected void draw(UiRenderBackend b,Theme t){throw new IllegalStateException();}};
        UiScene broken=new UiScene(exploding); broken.resize(20,20,1);
        try {broken.render(backend,Theme.DEFAULT);throw new AssertionError();} catch(IllegalStateException expected){}
        eq(0,backend.clips.size()); eq(0,backend.depth);
    }
    private static void motion() {
        Transition t=new Transition(0);
        t.target(1,100,100,Transition.Motion.NORMAL);
        eq(0.0,t.value(100)); eq(.5,t.value(150)); eq(1.0,t.value(200));
        t.target(0,150,100,Transition.Motion.NORMAL); eq(.5,t.value(150)); eq(0.0,t.value(250));
        t.target(1,250,100,Transition.Motion.REDUCED); eq(1.0,t.value(275));
        t.target(0,275,100,Transition.Motion.OFF); eq(0.0,t.value(275));
    }
    private static void contrast() {
        for(Theme t:new Theme[]{Theme.DEFAULT,Theme.HIGH_CONTRAST}) {
            for(int bg:new int[]{t.background,t.surface,t.elevated}) {
                check(ratio(t.primary,bg)>=4.5,"primary contrast"); check(ratio(t.secondary,bg)>=4.5,"secondary contrast");
            }
            check(ratio(t.background,t.accent)>=4.5,"accent label");
            for(Button.Kind kind : Button.Kind.values()) {
                Button button=new Button("action",kind,()->{});
                UiScene scene=new UiScene(button); scene.resize(100,32,1);
                FakeBackend backend=new FakeBackend();
                for (int state=0;state<4;state++) {
                    if(state==1)scene.mouseMove(5,5);
                    if(state==2)scene.mouseDown(5,5,0);
                    if(state==3){scene.mouseUp(5,5,0);button.setEnabled(false);}
                    scene.render(backend,t);
                    check(ratio(backend.lastTextColor,backend.lastFill)>=4.5,"button contrast " + kind + " state " + state);
                }
            }
        }
    }
    private static double ratio(int a,int b){double x=lum(a),y=lum(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    private static double lum(int c){return .2126*channel(c>>16)+.7152*channel(c>>8)+.0722*channel(c);}
    private static double channel(int c){double v=(c&255)/255.;return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
    private static void range() {
        VirtualRange r=new VirtualRange(10000,30,100,31);
        eq(1,r.first); eq(5,r.endExclusive);
        r=new VirtualRange(3,30,100,999); eq(0L,r.scroll); eq(3,r.endExclusive);
        r=new VirtualRange(Integer.MAX_VALUE,32,100,Long.MAX_VALUE);
        eq(Integer.MAX_VALUE,r.endExclusive); check(r.endExclusive-r.first<=5,"bounded rows");
        eq(0,new VirtualRange(5,30,0,90).endExclusive);
    }
    private static void roundTwo() {
        TextStyle plain=Theme.DEFAULT.body, bold=Theme.DEFAULT.heading;
        check(com.saymuc.spotifymod.ui.typography.SharedFont.supports('ã'),"Portuguese glyph");
        check(com.saymuc.spotifymod.ui.typography.SharedFont.supports('✓'),"checkmark glyph");
        check(!com.saymuc.spotifymod.ui.typography.SharedFont.supports(0x1f600),"unsupported deterministic fallback");
        eq(com.saymuc.spotifymod.ui.typography.SharedFont.glyph(0x25a1,false),
           com.saymuc.spotifymod.ui.typography.SharedFont.glyph(0x1f600,false));
        byte[] png=com.saymuc.spotifymod.ui.typography.SharedFont.png();
        check(png.length>1000 && png[0]==(byte)137 && png[1]==80,"embedded PNG");
        for (TextStyle style : new TextStyle[]{plain,bold}) {
            String value="Música · João — 😀";
            final int[] last={0},count={0};
            com.saymuc.spotifymod.ui.typography.SharedFont.draw(value,0,0,style,(glyph,x,y,size,color)->{
                check(x>=last[0]||count[0]==0,"glyph order");
                check(size>0,"glyph dimensions");last[0]=x;count[0]++;
            });
            check(com.saymuc.spotifymod.ui.typography.SharedFont.width(value,style)>last[0],"measurement and paint agree");
        }
        ClipTransform t=new ClipTransform();
        eq(new Rect(20,140,40,40),t.framebuffer(new Rect(10,10,20,20),200,200,2));
        t.push();t.translate(10,5);t.scale(1.5f);
        eq(new Rect(50,100,60,60),t.framebuffer(new Rect(10,10,20,20),200,200,2));
        t.pop();eq(new Rect(20,140,40,40),t.framebuffer(new Rect(10,10,20,20),200,200,2));
        eq(0xff808080,ShapeRenderer.blend(0xff000000,0xffffffff,.5));
        int[] created={0};VirtualList list=new VirtualList(20,100000,i->{created[0]++;return new Button("Row "+i,Button.Kind.SECONDARY,()->{});});
        UiScene scene=new UiScene(list);scene.resize(200,95,1);
        eq(5,list.children().size());eq(5,created[0]);
        scene.scroll(5,5,-2);scene.render(new FakeBackend(),Theme.DEFAULT);
        eq(40L,list.offset());eq(5,list.children().size());eq(7,created[0]);
        scene.scroll(5,5,1);scene.render(new FakeBackend(),Theme.DEFAULT);
        eq(20L,list.offset());eq(8,created[0]);
        for(int i=1;i<list.children().size();i++)check(list.children().get(i-1).bounds().y<list.children().get(i).bounds().y,"virtual focus order");
        list.refresh(2);scene.render(new FakeBackend(),Theme.DEFAULT);eq(0L,list.offset());eq(2,list.children().size());
        int[] toggleCalls={0};Toggle toggle=new Toggle("Allow",false,v->toggleCalls[0]++);
        UiScene toggleScene=new UiScene(toggle);toggleScene.resize(100,30,1);toggleScene.mouseDown(10,10,0);toggleScene.mouseUp(10,10,0);
        check(toggle.checked(),"toggle changed");eq(1,toggleCalls[0]);toggle.setChecked(false);eq(1,toggleCalls[0]);
        com.saymuc.spotifymod.ui.navigation.Navigation<String> nav=new com.saymuc.spotifymod.ui.navigation.Navigation<>("browse",3);
        nav.push("create");eq("create",nav.current());eq("browse",nav.back());eq("browse",nav.back());
        com.saymuc.spotifymod.ui.screens.ComponentPreview preview=new com.saymuc.spotifymod.ui.screens.ComponentPreview(()->{});
        UiScene demo=new UiScene(preview.root);
        for(int w:new int[]{160,240,320,640,1920}){
            demo.resize(w,Math.max(120,w/2),1);
            FakeBackend backend=new FakeBackend();demo.render(backend,Theme.DEFAULT);
            eq(0,backend.depth);eq(0,backend.clips.size());check(!preview.action.bounds().empty(),"preview action accessible");
            check(!backend.texts.contains("1234"),"preview PIN remains masked");
        }
    }
    private static final class FakeBackend implements UiRenderBackend {
        int depth, lastTextColor, lastFill;
        final Deque<Rect> clips=new ArrayDeque<>();
        final List<String> texts=new ArrayList<>();
        public void pushTransform(){depth++;}
        public void popTransform(){if(--depth<0)throw new AssertionError();}
        public void translate(float x,float y){}
        public void scale(float scale){}
        public void rect(Rect b,int c){}
        public void roundedRect(Rect b,int r,int c){lastFill=c;}
        public void gradient(Rect b,int a,int c){}
        public void text(String s,int x,int y,TextStyle style){texts.add(s);lastTextColor=style.color;}
        public int textWidth(String s,TextStyle t){return s.codePointCount(0,s.length())*6;}
        public int lineHeight(TextStyle t){return 12;}
        public void image(String id,Rect b){}
        public void pushClip(Rect b){if(!clips.isEmpty())eq(b,clips.peek().intersect(b));clips.push(b);}
        public void popClip(){clips.pop();}
    }
}
