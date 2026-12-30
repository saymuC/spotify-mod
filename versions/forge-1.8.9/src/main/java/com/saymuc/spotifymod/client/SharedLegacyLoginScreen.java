package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.screens.login.LoginScreen;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import java.awt.Desktop;
import java.net.URI;

final class SharedLegacyLoginScreen extends ForgeUiHost {
    SharedLegacyLoginScreen(GuiScreen parent,String url){
        super(parent,new LoginScreen(new LoginScreen.Actions(){
            public boolean openBrowser(){
                try{Desktop.getDesktop().browse(URI.create(url));return true;}catch(Exception ex){return false;}
            }
            public boolean copyLink(){
                try{GuiScreen.setClipboardString(url);return url.equals(GuiScreen.getClipboardString());}
                catch(RuntimeException ex){return false;}
            }
            public void close(){Minecraft.getMinecraft().displayGuiScreen(parent);}
        }),Theme.DEFAULT,1);
    }
}
