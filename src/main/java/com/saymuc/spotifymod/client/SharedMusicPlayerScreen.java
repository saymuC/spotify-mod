package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.screens.player.PlayerScreen;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
import java.util.*;

/** Opt-in production host until cross-version graphical acceptance is complete. */
final class SharedMusicPlayerScreen extends FabricUiHost {
    private static SharedMusicPlayerScreen world;
    private final PlayerUiBinding binding;
    private final PlayerScreen view;
    private final Map<String,Identifier> textures=new HashMap<>();
    static Screen forWorld(){
        if(!Boolean.getBoolean("spotify.ui.sharedPlayer"))return SpotifyScreen.forWorld();
        if(world==null)world=new SharedMusicPlayerScreen(createBinding());
        return world;
    }
    static void resetWorld(){if(world!=null)world.view.reset();world=null;}
    private static PlayerUiBinding createBinding(){
        return new PlayerUiBinding(SpotifyModClient.spotify(),SpotifyModClient.preferences(),SpotifyModClient::connectFromUi,
                ()->PartyClient.get().open(Minecraft.getInstance().screen),
                ()->Minecraft.getInstance().setScreen(new SharedMusicSettingsScreen(Minecraft.getInstance().screen)),
                ()->Minecraft.getInstance().setScreen(null));
    }
    private SharedMusicPlayerScreen(PlayerUiBinding b){this(b,new PlayerScreen(b,b.state()));}
    private SharedMusicPlayerScreen(PlayerUiBinding b,PlayerScreen v){super(null,v,Theme.DEFAULT,1);binding=b;view=v;}
    @Override protected void init(){view.update(binding.state());view.resume();super.init();}
    @Override public void tick(){
        view.update(binding.state());List<String> keys=view.visibleCovers();binding.prepareCovers(keys);
        textures.clear();for(String key:keys){Identifier id=CoverTextures.get(key);if(id!=null)textures.put(key,id);}
    }
    @Override protected Map<String,Identifier> images(){return textures;}
    @Override public void removed(){view.suspend();textures.clear();super.removed();}
    @Override public boolean keyPressed(KeyEvent event){
        if(!typing()&&SpotifyKeys.Action.OPEN.mapping.matches(event)){onClose();return true;}
        if(!typing()&&SpotifyKeys.Action.ROOMS.mapping.matches(event)){PartyClient.get().open(this);return true;}
        return super.keyPressed(event);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick){
        if(event.button()!=0&&SpotifyKeys.Action.OPEN.mapping.matchesMouse(event)){onClose();return true;}
        return super.mouseClicked(event,doubleClick);
    }
}
