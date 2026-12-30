package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.FabricUiHost;
import com.saymuc.spotifymod.ui.screens.login.LoginScreen;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Util;
import java.net.URI;

final class SharedMusicLoginScreen extends FabricUiHost {
    static Screen select(Screen parent,String url){
        return Boolean.getBoolean("spotify.ui.sharedPlayer")?new SharedMusicLoginScreen(parent,url):new SpotifyLoginScreen(url);
    }
    static boolean isLogin(Screen screen){return screen instanceof SpotifyLoginScreen||screen instanceof SharedMusicLoginScreen;}
    SharedMusicLoginScreen(Screen parent,String url){
        super(parent,new LoginScreen(new LoginScreen.Actions(){
            public boolean openBrowser(){
                try{Util.getPlatform().openUri(URI.create(url));return true;}catch(RuntimeException ex){return false;}
            }
            public boolean copyLink(){
                try{
                    var clipboard=Minecraft.getInstance().keyboardHandler;
                    clipboard.setClipboard(url);return url.equals(clipboard.getClipboard());
                }catch(RuntimeException ex){return false;}
            }
            public void close(){Minecraft.getInstance().setScreen(parent);}
        }),Theme.DEFAULT,1);
    }
}
