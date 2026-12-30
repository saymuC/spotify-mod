package com.saymuc.spotifymod.ui.screens.report;

import com.saymuc.spotifymod.ui.components.*;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
import com.saymuc.spotifymod.ui.typography.SharedFont;
import com.saymuc.spotifymod.ui.typography.TextFlow;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** A report is never dispatched until a separate explicit confirmation after reviewing the snapshot. */
public final class ReportScreen extends UiNode {
    public interface Actions {
        void review(String description,boolean includeLog,Consumer<List<String>> done);
        void send(Consumer<String> result);
        void close();
    }
    private final Actions actions;
    private final java.util.function.ToIntFunction<String> measure;
    private final Label title=new Label("Reportar erro",Label.Role.HEADING).fit();
    private final Label status=new Label("",Label.Role.MUTED).fit();
    private final Button primary,back;
    private final TextField description=new TextField(700,false,c->true,v->{});
    private final Toggle log=new Toggle("Incluir logs/latest.log (filtrado)",true,v->{});
    private ScrollColumn body;
    private List<String> review;
    private boolean preparing,sending,finished;
    private int wrappedWidth=-1;
    public ReportScreen(Actions actions){this(actions,s->SharedFont.width(s,Theme.DEFAULT.body));}
    public ReportScreen(Actions actions,java.util.function.ToIntFunction<String> measure){
        this.actions=Objects.requireNonNull(actions);this.measure=Objects.requireNonNull(measure);
        description.setPlaceholder("O que aconteceu? Como reproduzir?");
        primary=new Button("Revisar relatório",Button.Kind.PRIMARY,this::next);
        back=new Button("Cancelar",Button.Kind.SECONDARY,this::back);
        add(title);add(status);add(back);add(primary);build();
    }
    private void next(){
        if(preparing||sending||finished)return;
        if(review==null){
            if(description.value().trim().isEmpty()){status.setText("Descreva o problema antes de continuar.");return;}
            preparing=true;primary.setEnabled(false);back.setEnabled(false);description.setEnabled(false);log.setEnabled(false);
            status.setText("Preparando diagnóstico e log...");
            try{actions.review(description.value(),log.checked(),lines->{
                preparing=false;primary.setEnabled(true);back.setEnabled(true);description.setEnabled(true);log.setEnabled(true);
                if(lines==null){status.setText("Não foi possível preparar o relatório.");return;}
                review=lines;status.setText("Revise os dados abaixo. Nenhum envio foi feito.");
                build();primary.setLabel("Confirmar envio");back.setLabel("Editar / cancelar");
            });}catch(RuntimeException ex){preparing=false;primary.setEnabled(true);back.setEnabled(true);description.setEnabled(true);log.setEnabled(true);status.setText("Não foi possível preparar o relatório.");}
        }else{
            sending=true;primary.setEnabled(false);back.setEnabled(false);status.setText("Enviando relatório...");
            try{actions.send(result->{
                sending=false;finished=true;status.setText(result);
                back.setEnabled(true);back.setLabel("Fechar");primary.setLabel("Concluído");
            });}catch(RuntimeException ex){sending=false;finished=true;back.setEnabled(true);back.setLabel("Fechar");primary.setLabel("Concluído");status.setText("Falha ao iniciar o envio.");}
        }
    }
    private void back(){
        if(preparing||sending)return;
        if(review!=null&&!finished){review=null;status.setText("");primary.setLabel("Revisar relatório");back.setLabel("Cancelar");build();}
        else actions.close();
    }
    private void build(){
        if(body!=null){if(description.parent()==body)body.remove(description);if(log.parent()==body)body.remove(log);remove(body);}
        remove(back);remove(primary);body=new ScrollColumn();add(body);add(back);add(primary);
        if(review==null){
            append("Envie um relato voluntário para a equipe do mod.",Label.Role.BODY);
            append("Inclui nome, versão, Premium e diagnóstico do mod.",Label.Role.MUTED);
            append("O log pode conter dados pessoais. Confira a prévia; desmarque para não anexar.",Label.Role.MUTED);
            append("Nada é enviado sem sua confirmação.",Label.Role.BODY);
            body.append(description,30);body.append(log,28);
        }else{
            body.enableKeyboardScroll();
            append("Prévia do relatório • destino: Discord da equipe",Label.Role.HEADING);
            append("Tab e setas para rolar a prévia.",Label.Role.MUTED);
            int width=Math.max(32,wrappedWidth);
            for(String line:review){
                if(line.isEmpty()){body.append(new Label("",Label.Role.MUTED),10);continue;}
                // Enough lines to show all bounded diagnostic text; no silent ellipsis in the preview.
                for(String part:TextFlow.wrap(line,width,Math.max(1,line.codePointCount(0,line.length())),measure))
                    body.append(new Label(part,Label.Role.BODY),18);
            }
        }
    }
    private void append(String message,Label.Role role){
        for(String line:TextFlow.wrap(message,Math.max(32,wrappedWidth),message.length(),measure))
            body.append(new Label(line,role),role==Label.Role.HEADING?22:18);
    }
    @Override protected void layoutChildren(){
        Rect r=bounds().inset(6);int w=Math.min(500,r.width),x=r.x+(r.width-w)/2;
        if(w!=wrappedWidth){wrappedWidth=w;build();}
        int head=Math.min(25,r.height),foot=Math.min(30,r.height/4),statusH=Math.min(18,Math.max(0,r.height-head-foot));
        title.layout(new Rect(x,r.y,w,head));
        body.layout(new Rect(x,r.y+head,w,Math.max(0,r.height-head-foot-statusH-4)));
        status.layout(new Rect(x,r.bottom()-foot-statusH,w,statusH));
        int half=Math.max(0,(w-4)/2);
        back.layout(new Rect(x,r.bottom()-foot,half,foot));
        primary.layout(new Rect(x+half+Math.min(4,w),r.bottom()-foot,Math.max(0,w-half-Math.min(4,w)),foot));
    }
    @Override protected void draw(UiRenderBackend b,Theme t){b.rect(bounds(),t.background);}
}
