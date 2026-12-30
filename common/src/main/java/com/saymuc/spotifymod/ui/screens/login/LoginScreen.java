package com.saymuc.spotifymod.ui.screens.login;

import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import java.util.Objects;

/** Presentation only: the authorization URL stays inside the native adapter. */
public final class LoginScreen extends UiNode {
    public interface Actions {
        boolean openBrowser();
        boolean copyLink();
        void close();
    }
    private final Label status=new Label("",Label.Role.MUTED).fit();
    private final Label title=new Label("Conectar ao Spotify",Label.Role.HEADING).fit();
    private final ScrollColumn form=new ScrollColumn();
    private final Button close;
    public LoginScreen(Actions actions){
        Objects.requireNonNull(actions);
        add(title);add(form);add(status);
        form.append(new Label("Autorize sua conta no navegador.",Label.Role.BODY).fit(),24);
        form.append(new Label("A conexão será concluída pelo Spotify.",Label.Role.MUTED).fit(),20);
        form.append(new Button("Abrir no navegador",Button.Kind.PRIMARY,()->{
            status.setText(actions.openBrowser()?"Solicitação de abertura enviada.":"Não foi possível abrir. Copie o link.");
        }),32);
        form.append(new Button("Copiar link",Button.Kind.SECONDARY,()->{
            status.setText(actions.copyLink()?"Link copiado.":"Não foi possível copiar o link.");
        }),32);
        close=new Button("Fechar",Button.Kind.SECONDARY,actions::close);add(close);
    }
    @Override protected void layoutChildren(){
        Rect r=bounds().inset(8);int w=Math.min(360,r.width),x=r.x+(r.width-w)/2;
        int header=Math.min(26,r.height),footer=Math.min(28,r.height/4),feedback=Math.min(20,Math.max(0,r.height-header-footer));
        title.layout(new Rect(x,r.y,w,header));
        form.layout(new Rect(x,r.y+header,w,Math.max(0,r.height-header-footer-feedback)));
        status.layout(new Rect(x,r.bottom()-footer-feedback,w,feedback));
        close.layout(new Rect(x,r.bottom()-footer,w,footer));
    }
    @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
}
