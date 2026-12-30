package com.saymuc.spotifymod.ui.screens.settings;
import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import static com.saymuc.spotifymod.ui.screens.settings.SettingsView.*;
import java.util.*;

/** Searchable settings with independent scroll and persistent draft device name. */
public final class SettingsScreen extends UiNode {
    private final Actions actions;
    private State state;
    private String draft="",query="";
    private final ScrollColumn form=new ScrollColumn();
    private final TextField search,device;
    private final Label deviceLabel=new Label("Nome do dispositivo (próxima conexão)",Label.Role.MUTED);
    private final Label audio=new Label("Conta e áudio",Label.Role.HEADING),hud=new Label("Miniplayer e aparência",Label.Role.HEADING),keys=new Label("Atalhos",Label.Role.HEADING),support=new Label("Suporte",Label.Role.HEADING);
    private final Map<Action,Button> controls=new EnumMap<>(Action.class);
    private final Map<Action,String> terms=new EnumMap<>(Action.class);
    private final Button close;
    public SettingsScreen(Actions actions){
        this.actions=Objects.requireNonNull(actions);state=actions.state();draft=state.device;
        add(new Label("Configurações",Label.Role.HEADING));
        search=new TextField(100,false,c->true,v->{query=v;filter();});search.setPlaceholder("Buscar configurações");add(search);
        device=new TextField(64,false,c->true,v->draft=v);device.setValue(draft);
        form.append(audio,22);form.append(deviceLabel,18);form.append(device,28);
        append(Action.QUALITY,"Qualidade e áudio");append(Action.RECONNECT,"Reconectar conta");
        form.append(hud,24);
        append(Action.HUD,"HUD ativar desativar");append(Action.MENUS,"Menus sobreposição inventário");
        append(Action.LYRICS,"Letras sincronização");append(Action.LABELS,"Rótulos das teclas");
        append(Action.SIZE,"Tamanho escala");append(Action.FORMAT,"Formato presets");
        append(Action.STUDIO,"HUD Studio editor cores alinhamento transparência");
        append(Action.POSITION,"Posicionar HUD arrastar redimensionar");
        append(Action.PROFILES,"Perfis JSON importar exportar");
        form.append(keys,24);append(Action.KEYS,"Atalhos / teclas conflitos");
        form.append(support,24);append(Action.REPORT,"Reportar erro logs suporte diagnóstico");append(Action.UPDATES,"Atualizações versão Modrinth CurseForge");
        add(form);
        close=new Button("Salvar e voltar",Button.Kind.PRIMARY,()->invoke(Action.CLOSE));add(close);update();
    }
    private void append(Action action,String term){
        terms.put(action,term);Button button=new Button(term,Button.Kind.SECONDARY,()->invoke(action));controls.put(action,button);form.append(button,28);
    }
    private void invoke(Action action){
        if(action!=Action.QUALITY&&action!=Action.RECONNECT&&action!=Action.KEYS&&action!=Action.CLOSE&&action!=Action.REPORT&&action!=Action.UPDATES&&!state.available)return;
        save();actions.action(action);update();
    }
    public void save(){actions.saveDevice(draft);draft=actions.state().device;if(!device.value().equals(draft))device.setValue(draft);}
    public void update(){
        state=actions.state();
        controls.get(Action.QUALITY).setLabel("Qualidade: "+state.quality);
        controls.get(Action.RECONNECT).setLabel("Reconectar");
        controls.get(Action.HUD).setLabel("HUD: "+on(state.hud));
        controls.get(Action.MENUS).setLabel("Menus: "+on(state.menus));
        controls.get(Action.LYRICS).setLabel("Letras: "+on(state.lyrics));
        controls.get(Action.LABELS).setLabel("Rótulos das teclas: "+on(state.labels));
        controls.get(Action.SIZE).setLabel("Tamanho: "+state.size);
        controls.get(Action.FORMAT).setLabel("Formato: "+state.format);
        controls.get(Action.STUDIO).setLabel("HUD Studio");
        controls.get(Action.POSITION).setLabel("Posicionar HUD");
        controls.get(Action.PROFILES).setLabel("Perfis");
        controls.get(Action.KEYS).setLabel("Atalhos / teclas");
        controls.get(Action.REPORT).setLabel("Reportar erro");
        controls.get(Action.UPDATES).setLabel("Verificar atualizações");
        for(Map.Entry<Action,Button> e:controls.entrySet())e.getValue().setEnabled(state.available||e.getKey()==Action.QUALITY||e.getKey()==Action.RECONNECT||e.getKey()==Action.KEYS||e.getKey()==Action.REPORT||e.getKey()==Action.UPDATES);
    }
    private static String on(boolean b){return b?"Sim":"Não";}
    private void filter(){
        String q=query.trim().toLowerCase(Locale.ROOT);
        boolean showDevice=q.isEmpty()||"nome dispositivo conta".contains(q);deviceLabel.setVisible(showDevice);device.setVisible(showDevice);
        boolean a=showDevice,h=false,k=false,s=false;
        for(Map.Entry<Action,Button> e:controls.entrySet()){
            boolean visible=(terms.get(e.getKey())+" "+e.getValue().label()).toLowerCase(Locale.ROOT).contains(q);
            e.getValue().setVisible(visible);
            if(visible)switch(e.getKey()){case QUALITY:case RECONNECT:a=true;break;case KEYS:k=true;break;case REPORT:case UPDATES:s=true;break;default:h=true;}
        }
        audio.setVisible(a);hud.setVisible(h);keys.setVisible(k);support.setVisible(s);
    }
    @Override protected void layoutChildren(){
        Rect r=bounds().inset(6);int w=Math.min(420,r.width),x=r.x+(r.width-w)/2;
        children().get(0).layout(new Rect(x,r.y,w,23));
        search.layout(new Rect(x,r.y+24,w,28));
        close.layout(new Rect(x,r.bottom()-28,w,28));
        form.layout(new Rect(x,r.y+55,w,Math.max(0,r.height-86)));
    }
    @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
}
