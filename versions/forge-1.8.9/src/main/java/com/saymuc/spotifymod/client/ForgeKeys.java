package com.saymuc.spotifymod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import org.lwjgl.input.Keyboard;

final class ForgeKeys {
    enum Action {
        OPEN("open",Keyboard.KEY_O), MINI("mini",Keyboard.KEY_M), EDIT("edit_hud",Keyboard.KEY_NUMPADENTER),
        NEXT("next",Keyboard.KEY_NUMPAD6), PREVIOUS("previous",Keyboard.KEY_NUMPAD4), TOGGLE("toggle",Keyboard.KEY_NUMPAD5), SHUFFLE("shuffle",Keyboard.KEY_NUMPAD8),
        VOLUME_UP("volume_up",Keyboard.KEY_ADD), VOLUME_DOWN("volume_down",Keyboard.KEY_SUBTRACT),
        LYRICS("lyrics",Keyboard.KEY_DECIMAL), ROOMS("rooms",Keyboard.KEY_F7);
        final String id;final int defaultKey;KeyBinding mapping;
        int cachedCode=Integer.MIN_VALUE;String cachedLabel;
        Action(String id,int key){this.id="key.spotify-mod."+id;defaultKey=key;}
    }
    static void register(){
        for(Action a:Action.values()){
            a.mapping=new KeyBinding(a.id,a.defaultKey,"key.categories.spotify-mod");
            ClientRegistry.registerKeyBinding(a.mapping);
        }
    }
    static String label(Action action){
        int code=action.mapping.getKeyCode();
        if(action.cachedCode!=code){action.cachedCode=code;action.cachedLabel=displayLabel(code);}
        return action.cachedLabel;
    }
    private static String displayLabel(int code){
        if(code==0)return "—";
        switch(code){
            case Keyboard.KEY_ADD:return "+";case Keyboard.KEY_EQUALS:return "=";
            case Keyboard.KEY_SUBTRACT:case Keyboard.KEY_MINUS:return "-";
            case Keyboard.KEY_DECIMAL:case Keyboard.KEY_PERIOD:return ".";
            case Keyboard.KEY_NUMPADENTER:return "↵";case Keyboard.KEY_DIVIDE:return "/";case Keyboard.KEY_MULTIPLY:return "*";
            default:
                if(code<0)return "M"+(code+101);
                String name=Keyboard.getKeyName(code);
                if(name==null)return "?";
                if(name.length()==7&&name.startsWith("NUMPAD")&&Character.isDigit(name.charAt(6)))return name.substring(6);
                return name;
        }
    }
    static Action action(int key){
        if(key==0)return null;
        for(Action a:Action.values())if(a.mapping.getKeyCode()==key)return a;
        for(Action a:Action.values())if(a.mapping.getKeyCode()==a.defaultKey&&
                (a==Action.VOLUME_UP&&key==Keyboard.KEY_EQUALS||a==Action.VOLUME_DOWN&&key==Keyboard.KEY_MINUS||a==Action.LYRICS&&key==Keyboard.KEY_PERIOD)){
            for(KeyBinding b:Minecraft.getMinecraft().gameSettings.keyBindings)if(b!=a.mapping&&b.getKeyCode()==key)return null;
            return a;
        }
        return null;
    }
    static boolean onPress(int code,boolean screen){
        Action a=action(code);if(a==null)return false;
        var mc=Minecraft.getMinecraft();var service=ForgeSpotifyMod.service();var prefs=ForgeSpotifyMod.prefs();
        if(mc.theWorld==null)return false;
        switch(a){
            case OPEN:mc.displayGuiScreen((mc.currentScreen instanceof LegacyPlayerScreen||mc.currentScreen instanceof SharedLegacyPlayerScreen)?null:SharedLegacyPlayerScreen.select(mc.currentScreen));return true;
            case ROOMS:if((mc.currentScreen instanceof LegacyRoomsScreen||mc.currentScreen instanceof ClassicLegacyRoomsScreen))mc.displayGuiScreen(null);else PartyClient.get().open(mc.currentScreen);return true;
            default:break;
        }
        if(!service.playerMenusAllowed())return false;
        switch(a){
            case MINI:prefs.update(p->p.withHud(!p.hudEnabled()));break;
            case EDIT:mc.displayGuiScreen(new LegacyPositionScreen(mc.currentScreen));break;
            case NEXT:service.next();break;
            case PREVIOUS:service.previous();break;
            case TOGGLE:service.togglePlayback();break;
            case SHUFFLE:service.toggleShuffle(null);break;
            case VOLUME_UP:service.adjustVolume(true);break;
            case VOLUME_DOWN:service.adjustVolume(false);break;
            case LYRICS:prefs.update(p->p.withLyrics(!p.lyricsEnabled()));break;
            default:return false;
        }
        return true;
    }
    private ForgeKeys(){}
}
