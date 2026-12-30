package com.saymuc.spotifymod.ui;

import com.saymuc.spotifymod.ui.animation.Transition;
import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.*;
import com.saymuc.spotifymod.ui.input.UiKey;
import com.saymuc.spotifymod.ui.layout.*;
import com.saymuc.spotifymod.ui.render.*;
import com.saymuc.spotifymod.ui.theme.Theme;
import com.saymuc.spotifymod.ui.screens.party.PartyScreen;
import com.saymuc.spotifymod.ui.screens.party.PartyView;
import com.saymuc.spotifymod.ui.screens.player.PlayerView;
import com.saymuc.spotifymod.ui.screens.player.PlayerScreen;
import com.saymuc.spotifymod.ui.screens.settings.SettingsView;
import com.saymuc.spotifymod.ui.screens.settings.SettingsScreen;
import com.saymuc.spotifymod.ui.screens.hud.HudAppearanceScreen;
import com.saymuc.spotifymod.ui.screens.hud.HudAppearanceView;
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
        layout(); caching(); input(); text(); render(); motion(); contrast(); range(); roundTwo(); party(); keyboardForms(); sharedPlayer(); sharedSettings(); sharedHud(); sharedEditors(); certification(); reportConsent(); benchmarks();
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
        for(Theme t:new Theme[]{Theme.DEFAULT,Theme.HIGH_CONTRAST,Theme.CLASSIC_MENU}) {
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
    private static final class PartyActions implements PartyView.Actions {
        final List<PartyView.Intent> sent=new ArrayList<>();
        UUID response;
        int close,refresh,player,control;
        public UUID send(PartyView.Intent intent){sent.add(intent);response=UUID.randomUUID();return response;}
        public void refresh(){refresh++;}
        public boolean control(PartyView.Action action,long value){control++;return true;}
        public boolean suggest(String text){return !text.isEmpty();}
        public void player(){player++;}
        public void close(){close++;}
        public void guestAudio(){}
    }
    private static <T extends UiNode> T find(UiNode n,Class<T> type,java.util.function.Predicate<T> pred){
        if(!n.visible())return null;
        if(type.isInstance(n)&&pred.test(type.cast(n)))return type.cast(n);
        for(UiNode child:n.children()){T found=find(child,type,pred);if(found!=null)return found;}
        return null;
    }
    private static Button partyButton(PartyScreen screen,String label){return find(screen,Button.class,b->b.label().equals(label));}
    private static void press(PartyScreen screen,UiScene scene,String label){
        scene.render(new FakeBackend(),Theme.DEFAULT);
        Button b=partyButton(screen,label);check(b!=null&&b.focusable(),"button "+label);
        Rect r=b.bounds();double x=r.x+r.width/2.0,y=r.y+r.height/2.0;
        check(scene.mouseDown(x,y,0),"press "+label);check(scene.mouseUp(x,y,0),"release "+label);
        scene.render(new FakeBackend(),Theme.DEFAULT);
    }
    private static PartyView.Row room(UUID id,String name,boolean friend,boolean locked,boolean full){
        return new PartyView.Row(id,name,"Host",friend,true,locked,full,true,false);
    }
    private static void party(){
        PartyActions a=new PartyActions();PartyView.State st=new PartyView.State();st.available=true;st.ready=true;
        UUID publicRoom=UUID.randomUUID(),lockedRoom=UUID.randomUUID(),fullRoom=UUID.randomUUID();
        st.rooms=Arrays.asList(room(publicRoom,"Pública",false,false,false),room(lockedRoom,"Amigo",true,true,false),room(fullRoom,"Lotada",false,false,true));
        PartyScreen screen=new PartyScreen(a,st);UiScene scene=new UiScene(screen);scene.resize(640,360,1);
        scene.render(new FakeBackend(),Theme.DEFAULT);
        check(partyButton(screen,"Entrar")!=null,"directory populated");
        check(partyButton(screen,"Lotada")!=null&&!partyButton(screen,"Lotada").focusable(),"full disabled");
        press(screen,scene,"Amigos");check(partyButton(screen,"Lotada")==null,"friends filter");
        press(screen,scene,"Entrar");eq("JOIN",screen.pageName());
        press(screen,scene,"Entrar");eq(0,a.sent.size());
        TextField pin=find(screen,TextField.class,f->true);pin.setValue("1234");
        press(screen,scene,"Entrar");eq(1,a.sent.size());eq(lockedRoom,a.sent.get(0).target);eq("1234",a.sent.get(0).pin);
        press(screen,scene,"Entrar");eq(1,a.sent.size());check(screen.pending(),"pending suppresses double submit");
        st.response=UUID.randomUUID();screen.update(st);check(screen.pending(),"unrelated response");
        st.response=a.response;st.error="PIN inválido";screen.update(st);check(!screen.pending(),"correlated failure");
        press(screen,scene,"Cancelar");press(screen,scene,"Servidor");
        press(screen,scene,"Entrar");eq(publicRoom,a.sent.get(1).target);
        st.room=publicRoom;st.name="Minha sala";st.host=true;st.capacity=8;st.occupancy=1;st.duration=180000;st.position=12000;st.error="";st.response=a.response;
        st.queue=Collections.singletonList(new PartyView.Row(UUID.randomUUID(),"Teste","Artista",false,true,false,false,true,false));
        screen.update(st);eq("ACTIVE",screen.pageName());check(!screen.pending(),"joined");
        scene.render(new FakeBackend(),Theme.DEFAULT);
        press(screen,scene,"Próxima");eq(1,a.control);
        press(screen,scene,"Remover");eq(PartyView.Action.REMOVE,a.sent.get(2).action);
        st.response=a.response;screen.update(st);
        press(screen,scene,"Sair");press(screen,scene,"Encerrar para todos");eq("CONFIRM",screen.pageName());
        press(screen,scene,"Cancelar");eq(3,a.sent.size());press(screen,scene,"Sair");press(screen,scene,"Encerrar para todos");press(screen,scene,"Confirmar");
        eq(PartyView.Action.CLOSE,a.sent.get(3).action);check(a.sent.get(3).flag,"explicit close confirmation");
        st.room=null;st.host=false;st.response=a.response;screen.update(st);eq("BROWSE",screen.pageName());
        press(screen,scene,"Fechar");eq(1,a.close);eq(4,a.sent.size());
        press(screen,scene,"+ Criar sala");eq("CREATE",screen.pageName());
        press(screen,scene,"Criar sala");eq(PartyView.Action.CREATE,a.sent.get(4).action);eq(8,a.sent.get(4).capacity);
        st.available=false;screen.update(st);check(!screen.pending(),"disconnect clears pending");
        st.available=true;st.room=publicRoom;st.host=false;st.guest=true;st.permission=PartyView.Permission.DENY;
        st.audio="Faixa indisponível";st.guestConfigured=true;st.guestRetry=true;
        PartyScreen guest=new PartyScreen(a,st);UiScene guestScene=new UiScene(guest);guestScene.resize(427,240,1);
        FakeBackend guestBackend=new FakeBackend();guestScene.render(guestBackend,Theme.DEFAULT);
        eq("ACTIVE",guest.pageName());check(partyButton(guest,"+ Faixa")!=null&&!partyButton(guest,"+ Faixa").focusable(),"guest denied");
        check(partyButton(guest,"Próxima")==null,"no guest transport");
        check(partyButton(guest,"Tentar áudio").focusable(),"guest retry");
        check(guestBackend.texts.contains("Faixa indisponível"),"local audio separate from membership");
        press(guest,guestScene,"Salas");TextField search=find(guest,TextField.class,f->true);
        Rect sr=search.bounds();guestScene.mouseDown(sr.x+8,sr.y+8,0);guestScene.mouseUp(sr.x+8,sr.y+8,0);guestScene.paste("Amigo");
        guestScene.render(new FakeBackend(),Theme.DEFAULT);press(guest,guestScene,"Jogadores");press(guest,guestScene,"Voltar");press(guest,guestScene,"Salas");
        eq("Amigo",find(guest,TextField.class,f->true).value());
        st.room=null;st.guest=false;screen.update(st);

        for(int[] size:new int[][]{{320,240},{427,240},{640,360},{1280,720}}){
            st.available=true;st.room=publicRoom;st.host=true;screen.update(st);scene.resize(size[0],size[1],1);
            scene.render(new FakeBackend(),Theme.DEFAULT);
            for(Theme theme:new Theme[]{Theme.DEFAULT,Theme.CLASSIC_MENU}){
                scene.render(new FakeBackend(),theme);
                for(String control:new String[]{"Sair","Salas","Abrir player","+ Faixa","Anterior","Próxima","Posição","Config.","Convidar","Fila (1)","Pessoas (0)","Pedidos (0)"}){
                    Button b=partyButton(screen,control);check(b!=null&&b.focusable(),"available "+control+" at "+size[0]);
                    check(!b.bounds().empty()&&b.bounds().equals(b.bounds().intersect(screen.bounds())), "visible "+control+" at "+size[0]);
                }
            }
        }
    }

    private static void keyboardForms(){
        PartyActions a=new PartyActions();PartyView.State st=new PartyView.State();st.available=st.ready=true;
        PartyScreen screen=new PartyScreen(a,st);UiScene scene=new UiScene(screen);scene.resize(320,240,1);
        Button create=partyButton(screen,"+ Criar sala");check(scene.focusNode(create)&&scene.enter(),"open create via keyboard");
        eq("CREATE",screen.pageName());scene.render(new FakeBackend(),Theme.DEFAULT);
        Toggle protection=find(screen,Toggle.class,t->true);ScrollColumn sc=find(screen,ScrollColumn.class,c->true);
        check(protection.bounds().intersect(sc.bounds()).empty(),"PIN initially entirely clipped (review reproduction)");
        check(scene.tab(false),"first tab");
        for(int i=0;i<12&&!protection.focused();i++)check(scene.tab(false),"forward traversal");
        check(protection.focused(),"offscreen protection reachable via Tab");
        FakeBackend nativeBackend=new FakeBackend();nativeBackend.nativeMode=true;scene.render(nativeBackend,Theme.CLASSIC_MENU);check(nativeBackend.nativeButtons>2,"native skin renders room form controls");
        eq(protection.bounds(),protection.bounds().intersect(sc.bounds()));check(scene.enter()&&protection.checked(),"enable with Enter");
        check(scene.tab(false),"PIN field next");
        TextField pin=find(screen,TextField.class,f->f.focused());check(pin!=null,"PIN focused and visible");
        eq(pin.bounds(),pin.bounds().intersect(sc.bounds()));
        check(scene.paste("1234"),"keyboard PIN input");
        check(scene.tab(true)&&protection.focused(),"Shift+Tab returns to protection");
        check(scene.tab(true),"reverse traversal");check(partyButton(screen,"Permitir").focused(),"permission reached backwards");
        for(int i=0;i<10&&!partyButton(screen,"Criar sala").focused();i++)check(scene.tab(false),"reach create");
        check(scene.enter(),"submit");eq(PartyView.Action.CREATE,a.sent.get(0).action);eq("1234",a.sent.get(0).pin);
        st.room=UUID.randomUUID();st.name="Teste";st.host=true;st.capacity=8;st.occupancy=1;st.response=a.response;screen.update(st);
        check(scene.focusNode(partyButton(screen,"Config."))&&scene.enter(),"settings via keyboard");
        scene.render(new FakeBackend(),Theme.DEFAULT);
        Button clear=partyButton(screen,"Limpar fila");check(clear!=null,"settings destructive control exists");
        for(int i=0;i<18&&!clear.focused();i++)check(scene.tab(false),"settings traversal");
        check(clear.focused(),"settings bottom control reached");
        check(scene.enter(),"open confirmation");eq("CONFIRM",screen.pageName());eq(1,a.sent.size());
        scene.close();
        // Nested scrolling and ordinary offscreen controls must not be confused.
        ScrollColumn outer=new ScrollColumn(),inner=new ScrollColumn();Button target=new Button("target",Button.Kind.PRIMARY,()->{});
        inner.append(new Label("padding",Label.Role.BODY),180);inner.append(target,24);
        outer.append(new Label("padding",Label.Role.BODY),140);outer.append(inner,80);
        UiScene nested=new UiScene(outer);nested.resize(200,90,1);check(nested.tab(false)&&target.focused(),"nested scroll reveal");
        check(!target.bounds().intersect(inner.bounds()).intersect(outer.bounds()).empty(),"nested target visible");
        target.setEnabled(false);check(!nested.tab(false),"disabled scroll target excluded");
    }
    private static final class PlayerActions implements PlayerView.Actions {
        final List<java.util.function.Consumer<PlayerView.Result>> requests=new ArrayList<>();
        int searches,libraries,playlists,picks,plays,suggestions,controls;
        long lastSeek;
        public void search(String q,java.util.function.Consumer<PlayerView.Result> c){searches++;requests.add(c);}
        public void library(java.util.function.Consumer<PlayerView.Result> c){libraries++;requests.add(c);}
        public void playlist(String id,java.util.function.Consumer<PlayerView.Result> c){playlists++;requests.add(c);}
        public void pick(PlayerView.Item i,java.util.function.Consumer<Boolean> done){picks++;done.accept(true);}
        public void playPlaylist(String id,boolean shuffle,java.util.function.Consumer<Boolean> done){plays++;done.accept(true);}
        public boolean suggest(String input){suggestions++;return true;}
        public void control(PlayerView.Control c,long value){controls++;if(c==PlayerView.Control.SEEK)lastSeek=value;}
        public void login(){}public void rooms(){}public void settings(){}public void close(){}
        void deliver(int index,PlayerView.Item... rows){requests.get(index).accept(new PlayerView.Result(Arrays.asList(rows),PlayerView.Status.SUCCESS));}
    }
    private static void activate(UiScene scene,UiNode node){check(node!=null&&scene.focusNode(node),"focus");check(scene.enter(),"Enter");}
    private static Button button(UiNode root,String label){return find(root,Button.class,b->b.label().equals(label));}
    private static void sharedPlayer(){
        PlayerActions a=new PlayerActions();PlayerView.State state=new PlayerView.State();state.available=state.premium=true;state.duration=120000;
        PlayerScreen screen=new PlayerScreen(a,state);UiScene scene=new UiScene(screen);scene.resize(640,360,1);
        TextField search=find(screen,TextField.class,t->true);check(scene.focusNode(search)&&scene.paste("first")&&scene.enter(),"keyboard search");
        eq(1,a.searches);check(screen.loading(),"loading");
        activate(scene,button(screen,"Playlist"));eq("LIBRARY",screen.pageName());eq(1,a.libraries);
        PlayerView.Item song=new PlayerView.Item("song","Fixture track","Fixture artist","cover",1000,false);
        PlayerView.Item playlist=new PlayerView.Item("playlist","Favorite list","Fixture","playlist-cover",0,true);
        a.deliver(0,song);check(screen.shownItems().isEmpty(),"stale search response ignored");
        a.deliver(1,playlist);eq(1,screen.shownItems().size());
        TextField filter=find(screen,TextField.class,t->true);check(scene.focusNode(filter)&&scene.paste("missing"),"local filter");
        eq(0,screen.shownItems().size());eq(1,a.libraries);
        check(scene.keyInput(UiKey.SELECT_ALL,false,true)&&scene.paste("favorite"),"filter case insensitive");
        eq(1,screen.shownItems().size());scene.render(new FakeBackend(),Theme.DEFAULT);
        activate(scene,button(screen,"Abrir"));eq("PLAYLIST",screen.pageName());
        a.deliver(2,song);scene.render(new FakeBackend(),Theme.DEFAULT);
        activate(scene,button(screen,"Tocar playlist"));eq(1,a.plays);activate(scene,button(screen,"Tocar"));eq(1,a.controls);
        SeekBar bar=find(screen,SeekBar.class,b->true);check(scene.focusNode(bar)&&scene.keyInput(UiKey.END,false,false),"keyboard seek");eq(120000L,a.lastSeek);
        Rect r=bar.bounds();scene.mouseDown(r.x+r.width/2,r.y+r.height/2,0);scene.mouseUp(r.x+r.width/2,r.y+r.height/2,0);check(Math.abs(a.lastSeek-60000)<1000,"pointer seek");
        activate(scene,button(screen,"Voltar"));eq("LIBRARY",screen.pageName());a.deliver(3,playlist);
        activate(scene,button(screen,"Voltar"));eq("SEARCH",screen.pageName());
        eq("first",find(screen,TextField.class,t->true).value());
        state.party=true;state.host=false;state.premium=false;screen.update(state);scene.render(new FakeBackend(),Theme.DEFAULT);
        check(!button(screen,"Anterior").focusable()&&!button(screen,"Playlist").focusable(),"guest rights");
        check(scene.focusNode(find(screen,TextField.class,t->true))&&scene.paste("fixture")&&scene.enter(),"guest suggestion");eq(1,a.suggestions);
        activate(scene,button(screen,"Letras"));state.lyrics=Arrays.asList("Synthetic first line","Synthetic second line");state.lyricCursor=0;screen.update(state);
        FakeBackend b=new FakeBackend();scene.render(b,Theme.DEFAULT);check(b.texts.contains("Synthetic first line"),"lyrics metadata");
        state.premium=true;state.party=false;screen.update(state);scene.resize(320,240,1);
        scene.render(new FakeBackend(),Theme.DEFAULT);check(button(screen,"Buscar")!=null,"compact player search");
        activate(scene,button(screen,"Playlist"));check(screen.loading(),"new library request");
        int cancelled=a.requests.size()-1;screen.suspend();a.deliver(cancelled,playlist);check(screen.shownItems().isEmpty(),"closed view ignores pending response");
        screen.resume();check(a.requests.size()==cancelled+2,"library reloads through service on resume");
        a.deliver(cancelled+1,playlist);eq(1,screen.shownItems().size());
        screen.reset();eq("SEARCH",screen.pageName());check(screen.shownItems().isEmpty(),"world reset");
        java.util.function.ToIntFunction<String> width=s->s.codePointCount(0,s.length())*6;
        eq("😀…",com.saymuc.spotifymod.ui.typography.TextFlow.fit("😀🎵abc",12,width));
        List<String> wrapped=com.saymuc.spotifymod.ui.typography.TextFlow.wrap("one two three four",24,3,width);
        eq(3,wrapped.size());for(String line:wrapped)check(width.applyAsInt(line)<=24,"bounded lyric wrapping");

    }
    private static void sharedSettings(){
        final SettingsView.State st=new SettingsView.State();st.available=true;st.device="Old";st.quality="Normal";st.format="Compacto";st.size="80%";
        List<SettingsView.Action> calls=new ArrayList<>();
        SettingsScreen screen=new SettingsScreen(new SettingsView.Actions(){
            public SettingsView.State state(){return st;}
            public void saveDevice(String value){st.device=value;}
            public void action(SettingsView.Action a){calls.add(a);if(a==SettingsView.Action.LABELS)st.labels=!st.labels;}
        });
        UiScene scene=new UiScene(screen);scene.resize(320,240,1);
        TextField name=find(screen,TextField.class,t->t.value().equals("Old"));check(scene.focusNode(name),"device accessible");
        scene.keyInput(UiKey.SELECT_ALL,false,true);check(scene.paste("Fixture device"),"device draft");
        Button labels=button(screen,"Rótulos das teclas: Não");activate(scene,labels);eq("Fixture device",st.device);check(st.labels,"toggle via shared action");
        TextField filter=find(screen,TextField.class,t->t.value().isEmpty());check(scene.focusNode(filter)&&scene.paste("atalhos"),"settings search");
        check(button(screen,"Qualidade: Normal")==null,"filter hides unrelated controls");
        activate(scene,button(screen,"Atalhos / teclas"));eq(SettingsView.Action.KEYS,calls.get(calls.size()-1));
        st.available=false;screen.update();
        check(scene.focusNode(filter), "search accessible without login");
        scene.keyInput(UiKey.SELECT_ALL,false,true);scene.paste("reportar");
        activate(scene,button(screen,"Reportar erro"));eq(SettingsView.Action.REPORT,calls.get(calls.size()-1));
        check(scene.focusNode(filter),"update search available without login");
        scene.keyInput(UiKey.SELECT_ALL,false,true);scene.paste("atualizações");
        activate(scene,button(screen,"Verificar atualizações"));eq(SettingsView.Action.UPDATES,calls.get(calls.size()-1));scene.close();
    }

    private static void sharedHud(){
        HudAppearanceView.State st=new HudAppearanceView.State();
        st.selected="original";st.name="Original";st.emoji="♪";st.palette="Menta";
        st.profiles=Arrays.asList(new HudAppearanceView.Profile("original","Original","♪"));
        final List<HudAppearanceView.Action> calls=new ArrayList<>();
        final String[] deleted={null};final int[] previews={0};
        HudAppearanceScreen root=new HudAppearanceScreen(new HudAppearanceView.Actions(){
            public HudAppearanceView.State state(){return st;}
            public String perform(HudAppearanceView.Action action,String value,String extra,double amount){
                calls.add(action);switch(action){
                    case PRESET:st.format=HudAppearanceView.Format.valueOf(value);break;
                    case SCALE:st.scale+=amount;break;
                    case DELETE:deleted[0]=value;break;
                    case RENAME:st.name=value;st.emoji=extra;break;
                    default:break;
                }return "";
            }
            public void preview(UiRenderBackend backend,Rect area){check(!area.empty(),"preview area");previews[0]++;}
        });
        UiScene scene=new UiScene(root);scene.resize(320,240,1);scene.render(new FakeBackend(),Theme.DEFAULT);
        activate(scene,button(root,"Faixa"));eq(HudAppearanceView.Format.WIDE,st.format);
        activate(scene,button(root,"+"));check(st.scale>.8,"size increments");
        activate(scene,button(root,"Excluir perfil"));check(deleted[0]==null,"must confirm deletion");
        activate(scene,button(root,"Cancelar"));check(deleted[0]==null,"cancel keeps profile");
        activate(scene,button(root,"Excluir perfil"));activate(scene,button(root,"Confirmar exclusão"));eq("original",deleted[0]);
        activate(scene,button(root,"Copiar JSON"));eq(HudAppearanceView.Action.COPY,calls.get(calls.size()-1));
        scene.render(new FakeBackend(),Theme.DEFAULT);check(previews[0]>0,"preview drawn");
    }

    private static void sharedEditors(){
        java.util.List<com.saymuc.spotifymod.ui.screens.keys.KeybindScreen.Binding> keys=new ArrayList<>();
        for(int i=0;i<12;i++)keys.add(new com.saymuc.spotifymod.ui.screens.keys.KeybindScreen.Binding("key"+i,"Action "+i,"K"+i,i==11));
        int[] resets={0,0};
        com.saymuc.spotifymod.ui.screens.keys.KeybindScreen keyScreen=new com.saymuc.spotifymod.ui.screens.keys.KeybindScreen(new com.saymuc.spotifymod.ui.screens.keys.KeybindScreen.Actions(){
            public java.util.List<com.saymuc.spotifymod.ui.screens.keys.KeybindScreen.Binding> bindings(){return keys;}
            public void reset(String id){resets[0]++;}
            public void resetAll(){resets[1]++;}
            public void close(){}
        });
        UiScene ks=new UiScene(keyScreen);ks.resize(320,240,1);
        activate(ks,button(keyScreen,"K11"));eq("key11",keyScreen.selected());
        keyScreen.assigned();check(keyScreen.selected()==null,"capture cleared");
        activate(ks,button(keyScreen,"Restaurar padrões"));eq(1,resets[1]);
        com.saymuc.spotifymod.ui.screens.hud.HudElementView.State state=new com.saymuc.spotifymod.ui.screens.hud.HudElementView.State();
        com.saymuc.spotifymod.ui.screens.hud.HudElementView.Element e=new com.saymuc.spotifymod.ui.screens.hud.HudElementView.Element();
        e.id="title";e.name="Title";e.text=true;e.visible=true;e.alignment="Padrão";e.foreground="#FFFFFF";e.background="#111111";
        state.elements=Collections.singletonList(e);state.custom=true;state.canvasWidth=184;state.canvasHeight=99;
        final Rect[] preview={null};int[] gestures={0,0,0};
        com.saymuc.spotifymod.ui.screens.hud.HudElementScreen editor=new com.saymuc.spotifymod.ui.screens.hud.HudElementScreen(new com.saymuc.spotifymod.ui.screens.hud.HudElementView.Actions(){
            public com.saymuc.spotifymod.ui.screens.hud.HudElementView.State state(){return state;}
            public String perform(String id,com.saymuc.spotifymod.ui.screens.hud.HudElementView.Action a,String value,double delta){
                if(a==com.saymuc.spotifymod.ui.screens.hud.HudElementView.Action.VISIBILITY)e.visible=!e.visible;
                if(a==com.saymuc.spotifymod.ui.screens.hud.HudElementView.Action.FOREGROUND)return "HEX inválido";
                return "";
            }
            public void preview(UiRenderBackend b,Rect area,String selected){preview[0]=area;}
            public String begin(Rect area,double x,double y){return "title";}
            public void drag(double x,double y){gestures[0]++;}
            public void end(double x,double y){gestures[1]++;}
            public void cancel(){gestures[2]++;}
        });
        UiScene scene=new UiScene(editor);scene.resize(320,240,1);scene.render(new FakeBackend(),Theme.DEFAULT);
        activate(scene,button(editor,">"));activate(scene,button(editor,"Visível: Sim"));check(!e.visible,"hidden element toggled by keyboard");
        TextField color=find(editor,TextField.class,t->t.value().equals("#FFFFFF"));
        check(scene.focusNode(color),"clipped HEX reachable");scene.keyInput(UiKey.SELECT_ALL,false,true);scene.paste("#12");scene.enter();eq("#12",color.value());
        Rect r=preview[0];scene.mouseDown(r.x+5,r.y+5,0);scene.mouseMove(319,239);scene.mouseUp(319,239,0);
        eq(1,gestures[0]);eq(1,gestures[1]);scene.mouseUp(319,239,0);eq(1,gestures[1]);
        scene.mouseDown(r.x+5,r.y+5,0);scene.resize(640,360,1);eq(1,gestures[2]);scene.close();
    }

    private static void certification(){
        FrameProbe probe=new FrameProbe();eq(0,probe.count());eq(0L,probe.percentile(.95));
        for(int i=1;i<=3000;i++)probe.record(i);
        eq(2048,probe.count());eq(2898L,probe.percentile(.95));
        check(probe.summary("test").contains("frames=2048"),"bounded profiler report");
        int[] events={0,0,0};
        com.saymuc.spotifymod.ui.screens.login.LoginScreen login=new com.saymuc.spotifymod.ui.screens.login.LoginScreen(new com.saymuc.spotifymod.ui.screens.login.LoginScreen.Actions(){
            public boolean openBrowser(){events[0]++;return false;}
            public boolean copyLink(){events[1]++;return true;}
            public void close(){events[2]++;}
        });
        UiScene scene=new UiScene(login);scene.resize(320,240,1);
        FakeBackend b=new FakeBackend();scene.render(b,Theme.DEFAULT);eq(0,events[0]);eq(0,events[1]);
        activate(scene,button(login,"Abrir no navegador"));scene.render(b,Theme.DEFAULT);
        check(b.texts.contains("Não foi possível abrir. Copie o link."),"login failure feedback");
        activate(scene,button(login,"Copiar link"));activate(scene,button(login,"Fechar"));
        eq(1,events[0]);eq(1,events[1]);eq(1,events[2]);
        RgbPicker picker=new RgbPicker(c->events[0]++);
        picker.setColor(0x123456);scene=new UiScene(picker);scene.resize(320,96,1);
        check(scene.tab(false),"RGB red focus");check(scene.keyInput(UiKey.RIGHT,false,false),"RGB increment");
        eq(0x133456,picker.color());check(scene.tab(false),"RGB green focus");scene.keyInput(UiKey.END,false,false);
        eq(0x13ff56,picker.color());check(scene.tab(false),"RGB blue focus");scene.keyInput(UiKey.HOME,false,false);
        eq("#13FF00",RgbPicker.hex(picker.color()));eq(4,events[0]);
        scene.mouseDown(70,30,0);scene.mouseMove(190,30);scene.resize(320,100,1);
        eq(0x13ff00,picker.color());eq(4,events[0]);
        scene.mouseDown(70,30,0);scene.mouseMove(319,30);scene.mouseUp(319,30,0);
        eq(0xffff00,picker.color());eq(5,events[0]);
        TextField field=new TextField(40,false,c->true,v->{});field.setValue("Música · João");
        UiScene fieldScene=new UiScene(field);fieldScene.resize(160,19,1);
        FakeBackend fieldBackend=new FakeBackend();fieldScene.render(fieldBackend,Theme.DEFAULT);
        check(fieldBackend.smallestTextClip>=12,"short field retains full text line");
        Button longButton=new Button("A very long button label",Button.Kind.SECONDARY,()->{});
        UiScene small=new UiScene(longButton);small.resize(44,28,1);FakeBackend fit=new FakeBackend();small.render(fit,Theme.DEFAULT);
        check(fit.texts.get(0).endsWith("…")&&fit.textWidth(fit.texts.get(0),Theme.DEFAULT.body)<=40,"compact button ellipsis");
        eq("Enter",com.saymuc.spotifymod.ui.screens.keys.KeybindScreen.displayKey("↵"));
        // Real screen sizes (logical GUI) and both breakpoints; only feasible surfaces,
        // not impossible viewports smaller than a single control.
        for(int[] size:new int[][]{{320,240},{427,240},{640,360},{854,480},{1280,720},{1920,1080},{3840,2160}}){
            scene=new UiScene(login);scene.resize(size[0],size[1],1);
            scene.render(new FakeBackend(),Theme.DEFAULT);
            check(scene.focusNode(button(login,"Copiar link")),"login keyboard at "+size[0]);
            check(scene.focusNode(button(login,"Fechar")),"login close at "+size[0]);scene.close();
        }
    }

    private static void reportConsent(){
        int[] calls={0,0,0};boolean[] attached={false};
        com.saymuc.spotifymod.ui.screens.report.ReportScreen screen=new com.saymuc.spotifymod.ui.screens.report.ReportScreen(
            new com.saymuc.spotifymod.ui.screens.report.ReportScreen.Actions(){
                public void review(String text,boolean includeLog,java.util.function.Consumer<List<String>> done){calls[0]++;attached[0]=includeLog;done.accept(Collections.nCopies(32,text));}
                public void send(java.util.function.Consumer<String> result){calls[1]++;result.accept("Enviado");}
                public void close(){calls[2]++;}
            });
        UiScene scene=new UiScene(screen);scene.resize(320,240,1);
        activate(scene,button(screen,"Revisar relatório"));eq(0,calls[0]);eq(0,calls[1]);
        TextField input=find(screen,TextField.class,t->true);
        check(scene.focusNode(input)&&scene.paste("Falha de teste"),"report description accessible");
        activate(scene,button(screen,"Revisar relatório"));eq(1,calls[0]);eq(0,calls[1]);check(attached[0],"log included only in review");
        ScrollColumn preview=find(screen,ScrollColumn.class,t->true);
        check(scene.focusNode(preview)&&scene.keyInput(UiKey.END,false,false),"keyboard reaches end of report");
        scene.render(new FakeBackend(),Theme.DEFAULT);
        check(scene.keyInput(UiKey.HOME,false,false),"keyboard returns to report start");
        activate(scene,button(screen,"Editar / cancelar"));eq(0,calls[1]);
        eq("Falha de teste",input.value());
        Toggle include=find(screen,Toggle.class,t->true);check(scene.focusNode(include)&&scene.enter()&&!include.checked(),"keyboard disables log attachment");
        activate(scene,button(screen,"Revisar relatório"));eq(2,calls[0]);check(!attached[0],"log excluded from new review");
        activate(scene,button(screen,"Confirmar envio"));eq(1,calls[1]);
        button(screen,"Concluído").activate();eq(1,calls[1]);
        activate(scene,button(screen,"Fechar"));eq(1,calls[2]);scene.close();
    }
    private static void benchmarks(){
        com.saymuc.spotifymod.ui.screens.ComponentPreview catalogue=new com.saymuc.spotifymod.ui.screens.ComponentPreview(()->{throw new AssertionError("render command");});
        UiScene menu=new UiScene(catalogue.root);menu.resize(640,360,1);
        benchmark("static catalogue",menu,()->{},.50);
        PartyView.State state=new PartyView.State();state.available=state.ready=state.host=true;state.room=new UUID(0,1);
        state.name="Offline fixture";state.title="Fixture title";state.artist="Fixture artist";state.capacity=16;state.occupancy=2;state.duration=180000;
        List<PartyView.Row> queue=new ArrayList<>();for(int i=0;i<1000;i++)queue.add(new PartyView.Row(new UUID(0,i+2),"Fixture track "+i,"Artist",false,true,false,false,true,false));
        state.queue=queue;PartyActions actions=new PartyActions();PartyScreen party=new PartyScreen(actions,state);
        UiScene active=new UiScene(party);active.resize(640,360,1);
        benchmark("active Party (1000 entries)",active,()->{state.position=(state.position+50)%state.duration;party.update(state);},1.00);
        check(actions.sent.isEmpty()&&actions.control==0,"benchmark never dispatches commands");
    }
    private static void benchmark(String name,UiScene scene,Runnable tick,double target){
        CountingBackend backend=new CountingBackend();long[] samples=new long[1200];long maxCalls=0;
        for(int i=-800;i<samples.length;i++){
            backend.calls=0;long start=System.nanoTime();
            if(i%20==0)tick.run();
            scene.mouseMove(1,1);scene.render(backend,Theme.DEFAULT);
            long duration=System.nanoTime()-start;
            if(i>=0){samples[i]=duration;maxCalls=Math.max(maxCalls,backend.calls);}
        }
        Arrays.sort(samples);double p95=samples[(int)Math.ceil(samples.length*.95)-1]/1e6;
        check(maxCalls<5000,"bounded draw submissions, "+name);
        System.out.printf(Locale.ROOT,"UI benchmark (CPU-only model, not GPU/FPS): %s, p95=%.3f ms, target=%.2f ms, max submissions=%d%n",name,p95,target,maxCalls);
    }
    private static final class CountingBackend implements UiRenderBackend{
        long calls;
        public void pushTransform(){calls++;}public void popTransform(){calls++;}
        public void translate(float x,float y){}public void scale(float v){}
        public void rect(Rect b,int c){calls++;}public void roundedRect(Rect b,int r,int c){calls++;}
        public void gradient(Rect b,int a,int c){calls++;}
        public void text(String s,int x,int y,TextStyle style){
            com.saymuc.spotifymod.ui.typography.SharedFont.draw(s,x,y,style,(g,gx,gy,z,c)->calls++);
        }
        public int textWidth(String s,TextStyle style){return com.saymuc.spotifymod.ui.typography.SharedFont.width(s,style);}
        public int lineHeight(TextStyle style){return com.saymuc.spotifymod.ui.typography.SharedFont.lineHeight(style);}
        public void image(String id,Rect b){calls++;}public void pushClip(Rect b){calls++;}public void popClip(){calls++;}
    }

    private static final class FakeBackend implements UiRenderBackend {
        int depth, lastTextColor, lastFill,smallestTextClip=Integer.MAX_VALUE;
        boolean nativeMode;int nativeButtons;
        public boolean nativeControls(){return nativeMode;}
        public boolean nativeButton(Rect r,String label,boolean active,boolean highlighted,boolean selected){if(!nativeMode)return false;nativeButtons++;return true;}
        final Deque<Rect> clips=new ArrayDeque<>();
        final List<String> texts=new ArrayList<>();
        public void pushTransform(){depth++;}
        public void popTransform(){if(--depth<0)throw new AssertionError();}
        public void translate(float x,float y){}
        public void scale(float scale){}
        public void rect(Rect b,int c){}
        public void roundedRect(Rect b,int r,int c){lastFill=c;}
        public void gradient(Rect b,int a,int c){}
        public void text(String s,int x,int y,TextStyle style){texts.add(s);lastTextColor=style.color;if(!clips.isEmpty())smallestTextClip=Math.min(smallestTextClip,clips.peek().height);}
        public int textWidth(String s,TextStyle t){return s.codePointCount(0,s.length())*6;}
        public int lineHeight(TextStyle t){return 12;}
        public void image(String id,Rect b){}
        public void pushClip(Rect b){if(!clips.isEmpty())eq(b,clips.peek().intersect(b));clips.push(b);}
        public void popClip(){clips.pop();}
    }
}
