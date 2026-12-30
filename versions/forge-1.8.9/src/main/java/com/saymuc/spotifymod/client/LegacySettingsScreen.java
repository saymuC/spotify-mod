package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.resources.I18n;
import org.lwjgl.input.Keyboard;
import java.io.IOException;

final class LegacySettingsScreen extends LegacyScreen {
    final PreferencesStore store=ForgeSpotifyMod.prefs();
    private GuiTextField device;
    LegacySettingsScreen(GuiScreen parent){super(parent);}
    void build(){
        int x=width/2-100,y=26;var p=store.get();
        device=field(p.deviceName(),x,y,200,64);
        button("Qualidade: "+p.audioQuality(),x,y+24,200,()->{saveDevice();store.update(v->v.withDevice(v.deviceName(),PlayerPreferences.Quality.values()[(v.audioQuality().ordinal()+1)%3]));refresh();});
        button("HUD: "+p.hudEnabled(),x,y+48,98,()->{saveDevice();store.update(v->v.withHud(!v.hudEnabled()));refresh();});
        button("Menus: "+p.screenPlayerEnabled(),x+102,y+48,98,()->{saveDevice();store.update(v->v.withScreenPlayer(!v.screenPlayerEnabled()));refresh();});
        button("Letras: "+p.lyricsEnabled(),x,y+72,98,()->{saveDevice();store.update(v->v.withLyrics(!v.lyricsEnabled()));refresh();});
        button("Atalhos: "+p.shortcutLabelsEnabled(),x+102,y+72,98,()->{saveDevice();store.update(v->v.withShortcutLabels(!v.shortcutLabelsEnabled()));refresh();});
        button("Posicionar HUD",x,y+96,98,()->{saveDevice();mc.displayGuiScreen(new LegacyPositionScreen(this));});
        button("Keybinds",x+102,y+96,98,()->{saveDevice();mc.displayGuiScreen(new Bindings(this));});
        button("Reconectar",x,y+120,98,()->{saveDevice();var screen=new LegacyPlayerScreen(this);mc.displayGuiScreen(screen);screen.login(true);});
        button("Salvar / voltar",x+102,y+120,98,()->{saveDevice();back();});
        button("Atualizações",x+102,y+144,98,()->{saveDevice();mc.displayGuiScreen(new LegacyUpdatesScreen(this));});
        button("Reportar erro",x,y+144,98,()->{saveDevice();mc.displayGuiScreen(new LegacyReportScreen(this));});
    }
    private void saveDevice(){if(device!=null)store.update(p->p.withDevice(device.getText(),p.audioQuality()));}
    @Override public void onGuiClosed(){saveDevice();super.onGuiClosed();}
    void drawContent(int x,int y,float d){heading("Configurações Spotify");}
    static final class Bindings extends LegacyScreen{
        ForgeKeys.Action selected;
        Bindings(GuiScreen p){super(p);}
        void build(){
            for(var a:ForgeKeys.Action.values()){
                int i=a.ordinal(),x=width/2-122+(i%2)*124,y=22+(i/2)*Math.min(24,Math.max(20,(height-50)/6));
                button((selected==a?"...":I18n.format(a.id))+": "+ForgeKeys.label(a),x,y,122,()->{selected=a;refresh();});
            }
            button("Restaurar padrões",width/2-122,height-30,120,()->{for(var a:ForgeKeys.Action.values())a.mapping.setKeyCode(a.defaultKey);save();refresh();});
            button("Voltar",width/2+2,height-30,120,this::back);
        }
        void drawContent(int x,int y,float d){heading("Atalhos (sincronizados com Controles)");}
        @Override protected void keyTyped(char c,int key)throws IOException{
            if(selected!=null){selected.mapping.setKeyCode(key==Keyboard.KEY_ESCAPE?0:key);selected=null;save();refresh();return;}
            super.keyTyped(c,key);
        }
        @Override protected void mouseClicked(int x,int y,int button)throws IOException{
            if(selected!=null){selected.mapping.setKeyCode(button-100);selected=null;save();refresh();return;}
            super.mouseClicked(x,y,button);
        }
        private void save(){KeyBinding.resetKeyBindingArrayAndHash();mc.gameSettings.saveOptions();}
    }
}
