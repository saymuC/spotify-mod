package com.saymuc.spotifymod.client;

import java.util.Random;
import java.util.concurrent.TimeUnit;

/** Real deterministic behavior checks, runnable with or without Gradle/Minecraft. */
public final class PlayerBehaviorChecks {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void eq(Object expected, Object actual) {
        check(java.util.Objects.equals(expected, actual), "Expected " + expected + ", got " + actual);
    }
    private static final PlayerPreferences D = PlayerPreferences.DEFAULT;

    static void elementColors() {
        var p=D.profile();
        var colors=p.withColor(HudProfile.Element.TITLE,false,HudProfile.Colors.parse("#12AB34"))
                .withColor(HudProfile.Element.PLAY,true,0x334455).withColor(null,true,0x141414);
        eq(0xFF12AB34,colors.colors().resolve(HudProfile.Element.TITLE,false,0));
        eq(0xFF334455,colors.colors().resolve(HudProfile.Element.PLAY,true,0));
        eq(0xFF141414,colors.colors().resolve(null,true,0));
        eq(null,colors.colors().override(HudProfile.Element.ARTIST,false));
        eq(colors.colors(),colors.withScale(1.2).withPalette(HudProfile.Palette.OCEAN).copyAs("Copy","★").colors());
        eq(null,colors.withColor(HudProfile.Element.TITLE,false,null).colors().override(HudProfile.Element.TITLE,false));
        eq(null,HudProfile.Colors.parse("#GG1234"));eq(null,HudProfile.Colors.parse("#12"));
        eq("#12AB34",HudProfile.Colors.hex(0xFF12AB34));
    }

    static void playlistQueue() {
        var tracks=java.util.List.of("spotify:track:a","spotify:track:b","spotify:track:a","spotify:track:c","spotify:episode:x","bad");
        var ordered=PlaylistPlayback.plan(tracks,false,new Random(7));
        eq(tracks.subList(0,4),ordered);
        var shuffled=PlaylistPlayback.plan(tracks,true,new Random(7));
        check(!ordered.equals(shuffled),"Shuffle did not alter the order");
        eq(ordered.stream().sorted().toList(),shuffled.stream().sorted().toList());
        var actual=new java.util.ArrayList<String>();
        PlaylistPlayback.start(shuffled,u->actual.add("load:"+u),u->actual.add("queue:"+u));
        eq(java.util.List.of("load:"+shuffled.get(0),"queue:"+shuffled.get(1),"queue:"+shuffled.get(2),"queue:"+shuffled.get(3)),actual);
        try {PlaylistPlayback.start(ordered,u->{throw new IllegalStateException("failed");},u->{throw new AssertionError("Queued after failed load");});throw new AssertionError("Failure hidden");}
        catch(IllegalStateException expected){}
        try {PlaylistPlayback.plan(java.util.List.of("bad"),false,new Random());throw new AssertionError("Empty playlist accepted");}
        catch(IllegalArgumentException expected){}
    }

    static void playingIndicator() {
        var state=PlaybackState.EMPTY.withUri("spotify:track:a").withPlaying(true);
        check(PlayingIndicator.selected("spotify:track:a",state),"Current track not selected");
        check(!PlayingIndicator.selected("spotify:track:b",state),"Unrelated track selected");
        check(!PlayingIndicator.selected("",PlaybackState.EMPTY),"Empty track selected");
        for(int i=0;i<3;i++) {
            double last=PlayingIndicator.height(i,0,true);
            for(long n=10_000_000;n<1_000_000_000L;n+=10_000_000) {
                double h=PlayingIndicator.height(i,n,true);
                check(h>=.18&&h<=1.01&&Math.abs(last-h)<.04,"Visualizer jump");
                last=h;
            }
            eq(.18,PlayingIndicator.height(i,500_000_000,false));
        }
    }

    static void simpleFormatAndPreservation() {
        var title=HudProfile.Element.TITLE;
        var compact=D.profile().withBox(title,new HudProfile.Box(.35,.2,.4,.2,false))
                .withColor(title,false,0x123456).withColor(null,true,0x111111);
        var simple=compact.withFormat(PlayerPreferences.Format.SIMPLE,1);
        var layout=PanelLayout.template(simple);
        eq(true,layout.simple());
        eq(null,simple.colors().override(null,true));
        var shown=java.util.Set.of(HudProfile.Element.COVER,title,HudProfile.Element.PROGRESS,HudProfile.Element.INDICATOR);
        for(var element:HudProfile.Element.values())eq(shown.contains(element),layout.visible(element));
        var cover=layout.rect(HudProfile.Element.COVER);var t=layout.rect(title);
        var progress=layout.rect(HudProfile.Element.PROGRESS);var indicator=layout.rect(HudProfile.Element.INDICATOR);
        check(t.x()>=cover.x()+cover.w()&&progress.y()>=t.y()+t.h()&&indicator.x()>=progress.x()+progress.w(),"Simple elements overlap");
        for(var format:PlayerPreferences.Format.values()) {
            var profile=HudProfile.defaults(format,1);
            for(var e:HudProfile.Element.values()) {
                var b=PanelLayout.template(profile).box(e);
                profile=profile.withBox(e,b.shown(true)).withColor(e,false,0xABCDEF);
                eq(true,PanelLayout.template(profile).visible(e));
                eq(0xFFABCDEF,profile.colors().override(e,false));
                profile=profile.withBox(e,b.shown(false));
                eq(false,PanelLayout.template(profile).visible(e));
            }
        }
        var edited=simple.withBox(HudProfile.Element.ARTIST,layout.box(HudProfile.Element.ARTIST).shown(true))
                .withColor(HudProfile.Element.INDICATOR,false,0x445566);
        var back=edited.withFormat(PlayerPreferences.Format.COMPACT,.8);
        eq(compact.elements(),back.elements());eq(compact.colors(),back.colors());
        var again=back.withFormat(PlayerPreferences.Format.SIMPLE,1);
        eq(edited.elements(),again.elements());eq(edited.colors(),again.colors());
    }

    static void playlistCache() {
        var cache=new PlaylistCache();long epoch=cache.epoch(),ttl=PlaylistCache.TTL_NANOS;
        var a=LookupResult.success(java.util.List.of(new SearchItem("spotify:playlist:a","A","","")));
        var b=LookupResult.success(java.util.List.of(new SearchItem("spotify:track:b","B","","")));
        cache.put("library",a,0,epoch);cache.put("tracks:a",b,2,epoch);
        eq(a,cache.get("library",ttl-1));eq(b,cache.get("tracks:a",ttl-1));
        eq(null,cache.get("library",ttl));eq(b,cache.get("tracks:a",ttl));eq(null,cache.get("tracks:a",ttl+2));
        cache.put("bad",LookupResult.failure(),0,epoch);
        cache.put("partial",new LookupResult<>(b.items(),LookupResult.Status.PARTIAL),0,epoch);
        eq(null,cache.get("bad",0));eq(null,cache.get("partial",0));
        cache.put("empty",LookupResult.success(java.util.List.of()),0,epoch);check(cache.get("empty",0)!=null,"Successful empty not cached");
        cache.clear();eq(null,cache.get("empty",0));
        cache.put("late",a,0,epoch);eq(null,cache.get("late",0));
        epoch=cache.epoch();
        for(int i=0;i<PlaylistCache.MAX_ENTRIES;i++)cache.put("key"+i,a,0,epoch);
        eq(a,cache.get("key0",0));cache.put("extra",b,0,epoch);
        eq(null,cache.get("key1",0));eq(a,cache.get("key0",0));
        var large=LookupResult.success(java.util.Collections.nCopies(PlaylistCache.MAX_ITEMS,b.items().getFirst()));
        cache.put("large",large,0,epoch);eq(large,cache.get("large",0));eq(null,cache.get("key0",0));
        cache.put("oversize",LookupResult.success(java.util.Collections.nCopies(PlaylistCache.MAX_ITEMS+1,b.items().getFirst())),0,epoch);
        eq(null,cache.get("oversize",0));
        cache.put("next",b,0,epoch);eq(null,cache.get("large",0));eq(b,cache.get("next",0));
    }

    static void previousPress() {
        var previous = new PreviousPress();
        long ms = TimeUnit.MILLISECONDS.toNanos(1);
        eq(PreviousPress.Action.RESTART, previous.press("a", 0));
        eq(PreviousPress.Action.PREVIOUS, previous.press("a", 400 * ms));
        eq(PreviousPress.Action.RESTART, previous.press("a", 401 * ms));
        eq(PreviousPress.Action.RESTART, previous.press("a", 802 * ms));
        eq(PreviousPress.Action.RESTART, previous.press("b", 803 * ms));
        eq(PreviousPress.Action.PREVIOUS, previous.press("b", 900 * ms));
        previous.reset();
        eq(PreviousPress.Action.RESTART, previous.press("b", 901 * ms));
    }

    static void keyPressPolicy() {
        var policy = new KeyPressPolicy();
        eq(1, policy.presses(1, true, true));
        eq(0, policy.presses(15, true, true));
        eq(0, policy.presses(0, false, true));
        eq(2, policy.presses(2, false, true));
        eq(0, policy.presses(3, true, false));
        eq(0, policy.presses(1, true, true));
        eq(0, policy.presses(0, false, true));
        eq(1, policy.presses(1, false, true));
    }

    static void preferences() {
        eq("Minecraft (Spotify Mod)", new PlayerPreferences(null, null, true, true, true,
                null, null, null, null).deviceName());
        eq("Device", D.withDevice("  Device\n\t", PlayerPreferences.Quality.HIGH).deviceName());
        eq(64, D.withDevice("🎵".repeat(100), PlayerPreferences.Quality.NORMAL).deviceName().codePointCount(0, 128));
        var changed = D.withPosition(true, new PlayerPreferences.Position(3, -2)).withLyrics(false);
        eq(new PlayerPreferences.Position(1, 0), changed.hudPosition());
        eq(changed.hudPosition(), changed.screenPosition());
        eq(false, changed.lyricsEnabled());
        eq(true, D.lyricsEnabled());
        eq(new PlayerPreferences.Position(0, 0), new PlayerPreferences.Position(Double.NaN, Double.POSITIVE_INFINITY));
    }

    static void geometryAndHitboxes() {
        PanelLayout.Action[] actions = {PanelLayout.Action.PREVIOUS, PanelLayout.Action.TOGGLE, PanelLayout.Action.NEXT,
                PanelLayout.Action.VOLUME_DOWN, PanelLayout.Action.VOLUME_UP, PanelLayout.Action.LYRICS};
        for (var format : PlayerPreferences.Format.values()) for (var size : PlayerPreferences.Size.values()) {
            for (int width : new int[]{1, 80, 160, 320, 854, 1920}) for (int height : new int[]{1, 100, 180, 480, 1080}) {
                for (var pos : new PlayerPreferences.Position[]{new PlayerPreferences.Position(0, 0),
                        new PlayerPreferences.Position(.5, .5), new PlayerPreferences.Position(1, 1)}) {
                    var p = PanelLayout.place(format, size, pos, width, height);
                    var t = p.template();
                    check(p.x() >= 0 && p.y() >= 0 && p.scale() > 0, "Invalid origin/scale");
                    check(p.x() + t.width() * p.scale() <= width + 1e-8, "Outside viewport horizontally");
                    check(p.y() + t.height() * p.scale() <= height + 1e-8, "Outside viewport vertically");
                    for (int i = 0; i < actions.length; i++) {
                        var r = t.control(i);
                        check(r.x() >= 0 && r.x() + r.w() <= t.width() && r.y() + r.h() <= t.height(), "Control clipped");
                        if(t.visible(PanelLayout.CONTROLS[i]))eq(actions[i], p.action(p.x() + (r.x() + r.w() / 2.0) * p.scale(),
                                p.y() + (r.y() + r.h() / 2.0) * p.scale()));
                    }
                    eq(PanelLayout.Action.DRAG, p.action(p.x() + 5 * p.scale(), p.y() + 5 * p.scale()));
                    var bar = t.progress();
                    if(t.visible(HudProfile.Element.PROGRESS))eq(PanelLayout.Action.SEEK, p.action(p.x() + (bar.x() + 1) * p.scale(), p.y() + (bar.y() + 1) * p.scale()));
                    check(Math.abs(p.seekFraction(p.x() + (bar.x() + bar.w() / 2.0) * p.scale()) - .5) < 1e-8, "Seek mismatch");
                    check(!p.contains(p.x() - 1, p.y()), "Outside hit was intercepted");
                }
            }
        }
    }

    static void dragCapture() {
        var pointer = new PanelPointer();
        var start = new PlayerPreferences.Position(.5, .5);
        var p = PanelLayout.place(D.format(), D.size(), start, 800, 600);
        eq(false, pointer.press(p, 0, 0, 0, start));
        eq(false, pointer.drag(p, p.x() + 10, p.y() + 5, 0));
        eq(false, pointer.release(0).consumed());
        eq(true, pointer.press(p, p.x() + 10, p.y() + 5, 0, start));
        eq(true, pointer.drag(p, -500, -500, 0));
        eq(new PlayerPreferences.Position(0, 0), pointer.preview(start));
        eq(true, pointer.drag(p, 2000, 2000, 0));
        eq(new PlayerPreferences.Position(1, 1), pointer.preview(start));
        var released = pointer.release(0);
        eq(true, released.consumed());
        eq(new PlayerPreferences.Position(1, 1), released.position());
        eq(false, pointer.release(0).consumed());
        var control = p.template().control(2);
        eq(true, pointer.press(p, p.x() + (control.x() + 1) * p.scale(), p.y() + (control.y() + 1) * p.scale(), 0, start));
        eq(true, pointer.drag(p, -100, -100, 0));
        eq(null, pointer.release(0).position());
        eq(start, pointer.preview(start));

        // A right-click inside the overlay is consumed but never moves it.
        eq(true, pointer.press(p, p.x() + 10, p.y() + 5, 1, start));
        eq(true, pointer.drag(p, 0, 0, 1));
        eq(null, pointer.release(1).position());
        eq(start, pointer.preview(start));
    }

    static void customProfiles() {
        var profile=D.profile();
        var template=PanelLayout.template(profile);
        var e=HudProfile.Element.TITLE;
        var box=template.box(e);
        var hidden=profile.withBox(e,box.shown(false)).withPalette(HudProfile.Palette.ROSE);
        eq(false,PanelLayout.template(hidden).visible(e));
        eq(box,PanelLayout.template(hidden.withBox(e,box.shown(true))).box(e));
        var out=hidden.withBox(e,new HudProfile.Box(7,-5,3,9,true));
        var b=PanelLayout.template(out).rect(e);
        check(b.x()>=0&&b.y()>=PanelLayout.HEADER&&b.x()+b.w()<=template.width()&&b.y()+b.h()<=template.height(),"Imported element escaped");
        var next=template.box(HudProfile.Element.NEXT);
        var obscured=profile.withBox(HudProfile.Element.LYRICS,next);
        var geometry=PanelLayout.template(obscured);
        var control=geometry.rect(HudProfile.Element.NEXT);
        eq(PanelLayout.Action.NONE,geometry.action(control.x()+1,control.y()+1));
        var visible=obscured.withBox(HudProfile.Element.LYRICS,next.shown(false));
        eq(PanelLayout.Action.NEXT,PanelLayout.template(visible).action(control.x()+1,control.y()+1));
        var moved=box.move(999,999);
        check(moved.x()+moved.w()<=1+1e-9&&moved.y()+moved.h()<=1+1e-9,"Moved outside");
        var profiles=D.hudProfiles().add(hidden.rename("Teste","🎵"));
        eq(2,profiles.profiles().size());eq("Teste",profiles.active().name());
        check(!profiles.activeId().equals(profile.id()),"Import overwrote id");
        var deleted=profiles.delete(profiles.activeId());eq(1,deleted.profiles().size());eq(profile,deleted.active());
        var clean=deleted.delete(profile.id());check(!clean.activeId().equals(profile.id()),"Last profile not deleted");
        var common=D.withPosition(false,new PlayerPreferences.Position(.33,.62));
        eq(common.hudPosition(),common.screenPosition());
        for(int i=1;i<HudProfiles.MAX_PROFILES;i++) profiles=profiles.profiles().size()<HudProfiles.MAX_PROFILES?profiles.add(profile):profiles;
        eq(HudProfiles.MAX_PROFILES,profiles.profiles().size());
        try { profiles.add(profile);throw new AssertionError("Profile limit not enforced"); }catch(IllegalStateException expected){}
    }
    static void resizeAndText() {
        var p=PanelLayout.place(D.profile(),new PlayerPreferences.Position(.5,.5),800,500);
        var resize=new PanelResize(p,p.x()+p.template().width()*p.scale()-1,p.y()+p.template().height()*p.scale()-1,D.hudPosition());
        resize.drag(5000,5000,800,500);eq(HudProfile.MAX_SCALE,resize.result().scale());
        resize.drag(-5000,-5000,800,500);eq(HudProfile.MIN_SCALE,resize.result().scale());
        var text="Uma frase longa que precisa aparecer completa mesmo num painel pequeno";
        var pages=MiniText.prepare(text,17,10,10,String::length);
        var words=new java.util.ArrayList<String>();
        for(int i=0;i<pages.count();i++) words.addAll(pages.page(i*1000L,pages.count()*1000L));
        eq(text,String.join(" ",words));
        eq("2:03",MiniText.time(123987));eq("0:00",MiniText.time(-99));eq("100:00",MiniText.time(6000000));
        eq(0,VolumeSteps.adjust(1,false));eq(100,VolumeSteps.adjust(99,true));eq(40,VolumeSteps.adjust(35,true));
        eq(30,VolumeSteps.adjust(35,false));eq(65536,VolumeSteps.raw(150,65536));eq(32768,VolumeSteps.raw(50,65536));
        var actual=new java.util.concurrent.atomic.AtomicInteger(-1);
        var shown=new java.util.concurrent.atomic.AtomicInteger(35);
        VolumeSteps.apply(VolumeSteps.adjust(shown.get(),true),65536,actual::set,shown::set);
        eq(26214,actual.get());eq(40,shown.get());
        VolumeSteps.apply(VolumeSteps.adjust(shown.get(),false),65536,actual::set,shown::set);
        eq(22938,actual.get());eq(35,shown.get());
        try {VolumeSteps.apply(99,65536,value->{throw new IllegalStateException("offline");},shown::set);throw new AssertionError("Failed command accepted");}
        catch(IllegalStateException expected){} eq(35,shown.get());
    }
    static void boundedGeometryPerformance() {
        var random = new Random(43);
        var formats = PlayerPreferences.Format.values();
        var sizes = PlayerPreferences.Size.values();
        var pos = new PlayerPreferences.Position(.35, .8);
        long count = 0;
        // Warmup then exercise more than 100k layouts with changing resolutions. This measures
        // pure layout work, NOT GPU/render FPS or Spotify decoding.
        for (int i = 0; i < 120_000; i++) {
            int w = 80 + random.nextInt(1920), h = 80 + random.nextInt(1080);
            var p = PanelLayout.place(formats[i % formats.length], sizes[i % sizes.length], pos, w, h);
            if (p.contains(p.x() + .1, p.y() + .1)) count++;
            check(p.scale() > 0, "Invalid calculated scale");
        }
        eq(120_000L, count);
    }

    static void nextLyricsCache() {
        var cache=new TrackCache<String>();
        var a=cache.begin("a",0);check(a!=null,"No request");eq(null,cache.begin("a",0));
        var b=cache.begin("b",0);check(b!=null,"No next request");eq(null,cache.begin("c",0));
        check(cache.complete(b,"prefetched",false,10),"Prefetch lost");eq("prefetched",cache.get("b",11));
        eq(null,cache.begin("b",12));cache.complete(a,"unavailable",true,10);
        eq("unavailable",cache.get("a",TrackCache.FAILURE_TTL));eq(null,cache.get("a",TrackCache.FAILURE_TTL+10));
        eq(null,cache.get("b",TrackCache.TTL+10));
        var old=cache.begin("old",TrackCache.TTL+11);cache.clear();
        check(!cache.complete(old,"stale",false,TrackCache.TTL+12),"World leak");eq(null,cache.get("old",TrackCache.TTL+12));
        for(int i=0;i<40;i++){var ticket=cache.begin("track"+i,0);check(cache.complete(ticket,"ok",false,0),"Cache full");}
        eq(null,cache.get("track0",1));eq("ok",cache.get("track39",1));
    }
    static void windowAndRecovery() {
        var queue=new java.util.ArrayList<String>();
        var list=java.util.stream.IntStream.range(0,2000).mapToObj(i->"spotify:track:"+i).toList();
        var window=new PlaylistWindow(list);
        window.appendNext(queue::add);window.appendNext(queue::add);eq(java.util.List.of(list.get(1)),queue);
        window.observed(list.get(0),queue::add);eq(1,queue.size());
        for(int i=1;i<list.size();i++)window.observed(list.get(i),queue::add);
        eq(list.subList(1,list.size()),queue);eq("",window.upcoming());
        window.observed("external",queue::add);eq(false,window.active());
        var duplicate=new PlaylistWindow(java.util.List.of("a","a","b"));
        queue.clear();duplicate.appendNext(queue::add);duplicate.observed("a",queue::add);duplicate.observed("a",queue::add);eq(java.util.List.of("a","b"),queue);
        var recovery=new PlaybackRecovery();String uri=list.getFirst();
        recovery.loading(0);eq(false,recovery.stalled(PlaybackRecovery.LOAD_TIMEOUT-1));eq(true,recovery.stalled(PlaybackRecovery.LOAD_TIMEOUT));eq(false,recovery.stalled(PlaybackRecovery.LOAD_TIMEOUT+1));
        recovery.failed(uri,123,0);recovery.dropped();eq(null,recovery.poll(999_000_000_000L));recovery.established(10_000_000_000L);
        eq(null,recovery.poll(14_999_999_999L));eq(new PlaybackRecovery.Retry(uri,123),recovery.poll(15_000_000_000L));
        recovery.failed(uri,0,15_000_000_000L);eq(null,recovery.poll(24_999_999_999L));check(recovery.poll(25_000_000_000L)!=null,"Second retry missing");
        recovery.failed(uri,0,25_000_000_001L);eq(true,recovery.exhausted());eq(null,recovery.poll(Long.MAX_VALUE));recovery.finished();eq(false,recovery.exhausted());
        recovery.failed(uri,1,0);recovery.cancel();eq(null,recovery.poll(30_000_000_000L));
        recovery.panic(uri,123,0,false);eq(null,recovery.poll(30_000_000_000L));
        recovery.panic(uri,123,0,true);
        var retry=recovery.poll(5_000_000_000L);check(retry!=null,"Panic while playing did not recover");
        for(int i=0;i<5;i++){recovery.defer(retry,(i+1)*5_000_000_000L);retry=recovery.poll((i+2)*5_000_000_000L);check(retry!=null,"Readiness consumed retry");}
        recovery.finished();eq(false,recovery.waiting());
    }
    static void customCanvasAndPalette() {
        var p=HudProfile.custom("Meu formato");var t=PanelLayout.template(p);
        for(var e:HudProfile.Element.values())eq(false,t.visible(e));
        for(var e:new HudProfile.Element[]{HudProfile.Element.COVER,HudProfile.Element.TITLE,HudProfile.Element.PLAY}){
            var b=PanelLayout.showBox(p,e);p=p.withBox(e,b);
        }
        t=PanelLayout.template(p);var cover=t.rect(HudProfile.Element.COVER);var title=t.rect(HudProfile.Element.TITLE);
        check(cover.x()+cover.w()<=title.x()||title.x()+title.w()<=cover.x()||cover.y()+cover.h()<=title.y()||title.y()+title.h()<=cover.y(),"Unexpected overlap");
        var oldTitle=t.box(HudProfile.Element.TITLE);
        var colliding=oldTitle.move(t.box(HudProfile.Element.COVER).x(),t.box(HudProfile.Element.COVER).y());
        var fitted=PanelLayout.fitBox(p,HudProfile.Element.TITLE,colliding);
        check(!fitted.equals(colliding),"No attempt to avoid overlapping an element");
        var elements=p.elements();p=p.withCanvas(320,240);t=PanelLayout.template(p);eq(elements,p.elements());eq(320,t.width());eq(240,t.height());
        for(var e:HudProfile.Element.values()){var r=t.rect(e);check(r.x()>=0&&r.y()>=0&&r.x()+r.w()<=t.width()&&r.y()+r.h()<=t.height(),"Clipped element");}
        eq(96,p.withCanvas(-5,999).canvas().width());eq(240,p.withCanvas(-5,999).canvas().height());
        eq(0xFFFF0000,ColorPickerModel.rgb(0,1,1));eq(0xFFFFFFFF,ColorPickerModel.rgb(.3,0,1));eq(0xFF000000,ColorPickerModel.rgb(.3,1,0));
        eq(37,ColorPickerModel.cells(8).size());eq(true,ColorPickerModel.hit(0,0,8));eq(false,ColorPickerModel.hit(8,6,8));
        for(int rgb:new int[]{0xFF123456,0xFF000000,0xFFFFFFFF,0xFFFF0022}){var hsv=ColorPickerModel.hsv(rgb);eq(rgb,ColorPickerModel.rgb(hsv[0],hsv[1],hsv[2]));}
    }

    public static void main(String[] args) {
        nextLyricsCache();windowAndRecovery();customCanvasAndPalette();elementColors();playlistQueue();playingIndicator();simpleFormatAndPreservation();playlistCache();
        previousPress();
        keyPressPolicy();
        preferences();
        geometryAndHitboxes();
        dragCapture();
        customProfiles();
        resizeAndText();
        long start = System.nanoTime();
        boundedGeometryPerformance();
        System.out.printf("PASS: 16 player behavioral scenarios; 120,000 layouts in %.1f ms%n", (System.nanoTime() - start) / 1_000_000.0);
    }
}
