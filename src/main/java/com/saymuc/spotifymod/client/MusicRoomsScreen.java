package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.screens.party.PartyScreen;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
import java.util.*;

/** Minecraft host only; the entire Party presentation is shared. */
final class MusicRoomsScreen extends FabricUiHost {
    private final PartyUiBinding binding;
    private final PartyScreen view;
    private final Map<String,Identifier> textures=new HashMap<>();
    MusicRoomsScreen(Screen parent){this(parent,new PartyUiBinding(()->Minecraft.getInstance().setScreen(SharedMusicPlayerScreen.forWorld()),
        ()->close(parent),uri->net.minecraft.util.Util.getPlatform().openUri(uri)));}
    private MusicRoomsScreen(Screen parent,PartyUiBinding binding){this(parent,binding,new PartyScreen(binding,binding.state()));}
    private MusicRoomsScreen(Screen parent,PartyUiBinding binding,PartyScreen view){super(parent,view,Theme.playerMenu(),1);this.binding=binding;this.view=view;}
    private static void close(Screen parent){Minecraft.getInstance().setScreen(parent);if(PartyClient.get().available())PartyClient.get().refresh();}
    @Override public void onClose(){super.onClose();if(PartyClient.get().available())PartyClient.get().refresh();}
    void changed(){view.update(binding.state());}
    @Override public void tick(){changed();textures.clear();for(String key:binding.imageKeys()){Identifier id=CoverTextures.get(key);if(id!=null)textures.put(key,id);}}
    @Override protected Map<String,Identifier> images(){return textures;}
    @Override public boolean keyPressed(KeyEvent e){if(!typing()&&SpotifyKeys.Action.ROOMS.mapping.matches(e)){onClose();return true;}return super.keyPressed(e);}
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){if(e.button()!=0&&SpotifyKeys.Action.ROOMS.mapping.matchesMouse(e)){onClose();return true;}return super.mouseClicked(e,doubleClick);}
}
