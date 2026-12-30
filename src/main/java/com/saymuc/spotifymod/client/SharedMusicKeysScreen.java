package com.saymuc.spotifymod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.screens.keys.KeybindScreen;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.util.*;

final class SharedMusicKeysScreen extends FabricUiHost {
    private final KeybindScreen view;
    private final Set<Integer> held=new HashSet<>(), captured=new HashSet<>();
    SharedMusicKeysScreen(Screen parent){this(parent,new KeybindScreen(new KeybindScreen.Actions(){
        public List<KeybindScreen.Binding> bindings(){
            List<KeybindScreen.Binding> rows=new ArrayList<>();
            for(var a:SpotifyKeys.Action.values())rows.add(new KeybindScreen.Binding(a.name(),Component.translatable(a.id).getString(),KeybindScreen.displayKey(SpotifyKeys.shortLabel(a)),SpotifyKeys.conflict(Minecraft.getInstance(),a)));
            return rows;
        }
        public void reset(String id){var a=SpotifyKeys.Action.valueOf(id);SpotifyKeys.rebind(Minecraft.getInstance(),a,a.mapping.getDefaultKey());}
        public void resetAll(){for(var a:SpotifyKeys.Action.values())reset(a.name());}
        public void close(){Minecraft.getInstance().setScreen(parent);}
    }));}
    private SharedMusicKeysScreen(Screen parent,KeybindScreen view){super(parent,view,Theme.DEFAULT,1);this.view=view;}
    private void assign(InputConstants.Key key){SpotifyKeys.rebind(Minecraft.getInstance(),SpotifyKeys.Action.valueOf(view.selected()),key);view.assigned();}
    @Override public boolean keyPressed(KeyEvent event){
        boolean first=held.add(event.key());
        if(captured.contains(event.key()))return true;
        if(view.selected()!=null){if(first){captured.add(event.key());assign(event.key()==GLFW.GLFW_KEY_ESCAPE?InputConstants.UNKNOWN:InputConstants.getKey(event));}return true;}
        return super.keyPressed(event);
    }
    @Override public boolean keyReleased(KeyEvent e){held.remove(e.key());captured.remove(e.key());return super.keyReleased(e);}
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){
        if(view.selected()!=null){assign(InputConstants.Type.MOUSE.getOrCreate(e.button()));return true;}
        return super.mouseClicked(e,doubleClick);
    }
    @Override public void removed(){held.clear();captured.clear();view.assigned();super.removed();}
}
