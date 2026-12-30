package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.screens.keys.KeybindScreen;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.resources.I18n;
import org.lwjgl.input.Keyboard;
import java.util.*;

final class SharedLegacyKeysScreen extends ForgeUiHost {
    private final KeybindScreen view;
    SharedLegacyKeysScreen(GuiScreen parent){this(parent,new KeybindScreen(new KeybindScreen.Actions(){
        public List<KeybindScreen.Binding> bindings(){
            var mc=Minecraft.getMinecraft();List<KeybindScreen.Binding> rows=new ArrayList<>();
            for(var a:ForgeKeys.Action.values()){
                int key=a.mapping.getKeyCode();boolean conflict=false;
                if(key!=0)for(KeyBinding b:mc.gameSettings.keyBindings)if(b!=a.mapping&&b.getKeyCode()==key){conflict=true;break;}
                rows.add(new KeybindScreen.Binding(a.name(),I18n.format(a.id),KeybindScreen.displayKey(ForgeKeys.label(a)),conflict));
            }
            return rows;
        }
        public void reset(String id){var a=ForgeKeys.Action.valueOf(id);a.mapping.setKeyCode(a.defaultKey);save();}
        public void resetAll(){for(var a:ForgeKeys.Action.values())a.mapping.setKeyCode(a.defaultKey);save();}
        public void close(){Minecraft.getMinecraft().displayGuiScreen(parent);}
    }));}
    private SharedLegacyKeysScreen(GuiScreen parent,KeybindScreen view){super(parent,view,Theme.DEFAULT,1);this.view=view;}
    private static void save(){KeyBinding.resetKeyBindingArrayAndHash();Minecraft.getMinecraft().gameSettings.saveOptions();}
    private void assign(int code){ForgeKeys.Action.valueOf(view.selected()).mapping.setKeyCode(code);save();view.assigned();}
    @Override protected void keyTyped(char c,int key){if(view.selected()!=null){if(!Keyboard.isRepeatEvent())assign(key==Keyboard.KEY_ESCAPE?0:key);return;}super.keyTyped(c,key);}
    @Override public void onGuiClosed(){view.assigned();super.onGuiClosed();}
    @Override protected void mouseClicked(int x,int y,int b){if(view.selected()!=null){assign(b-100);return;}super.mouseClicked(x,y,b);}
}
