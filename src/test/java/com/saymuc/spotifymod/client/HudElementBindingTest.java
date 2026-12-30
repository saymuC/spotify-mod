package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.screens.hud.HudElementView.Action;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class HudElementBindingTest {
    @TempDir Path directory;
    @Test void editsExistingSchemaAndCommitsOnlyOnRelease() throws Exception {
        Path file=directory.resolve("config.json");
        PlayerPreferences expected;
        try(var store=new PreferencesStore(file,e->{throw new AssertionError(e);})){
            var binding=new HudElementBinding(store,a->{},s->s);
            var original=store.get();
            assertFalse(binding.perform("TITLE",Action.FOREGROUND,"#12",0).isEmpty());
            assertEquals(original,store.get());
            assertEquals("",binding.perform("TITLE",Action.FOREGROUND,"#123456",0));
            assertEquals(0xff123456,store.get().profile().colors().resolve(HudProfile.Element.TITLE,false,0));
            binding.perform("TITLE",Action.TRANSPARENT,"",0);
            assertEquals(0,store.get().profile().colors().resolve(HudProfile.Element.TITLE,true,-1));
            binding.perform("TITLE",Action.ALIGN,"",0);
            assertEquals(HudProfile.Alignment.LEFT,PanelLayout.template(store.get().profile()).box(HudProfile.Element.TITLE).alignment());
            binding.perform("TITLE",Action.CLEAR_BACKGROUND,"",0);
            assertNull(store.get().profile().colors().override(HudProfile.Element.TITLE,true));
            store.update(p->p.withPosition(true,new PlayerPreferences.Position(.5,.5)));
            Rect area=new Rect(0,0,400,260);
            var before=store.get();
            var placement=PanelLayout.place(before.profile(),before.hudPosition(),area.width,area.height);
            double x=placement.x()+placement.scale()*2,y=placement.y()+placement.scale()*2;
            assertEquals("",binding.begin(area,x,y));
            binding.drag(x+20,y+10);assertEquals(before,store.get());
            binding.cancel();binding.end(x+20,y+10);assertEquals(before,store.get());
            assertEquals("",binding.begin(area,x,y));
            binding.end(x+20,y+10);
            assertNotEquals(before.hudPosition(),store.get().hudPosition());
            assertEquals(before.profile(),store.get().profile());
            var current=store.get();
            placement=PanelLayout.place(current.profile(),current.hudPosition(),area.width,area.height);
            var title=placement.template().rect(HudProfile.Element.TITLE);
            x=placement.x()+(title.x()+1)*placement.scale();
            y=placement.y()+(title.y()+1)*placement.scale();
            assertEquals("TITLE",binding.begin(area,x,y));
            binding.drag(x-5,y+3);assertEquals(current,store.get());
            binding.end(x-5,y+3);
            assertNotEquals(current.profile(),store.get().profile());
            expected=store.get();
        }
        assertEquals(expected,ConfigFile.read(file));
    }
}
