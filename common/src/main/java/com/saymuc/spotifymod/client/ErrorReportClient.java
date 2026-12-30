package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.saymuc.spotifymod.report.ReportDiagnostics;
import com.saymuc.spotifymod.report.ReportPayload;
import com.saymuc.spotifymod.ui.screens.report.ReportScreen;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** One in-flight request, no automatic retries, no webhook or secret in the distributed client. */
final class ErrorReportClient {
    private static final Gson JSON=new Gson();
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"spotify-error-report");t.setDaemon(true);return t;});
    private static final AtomicBoolean IN_FLIGHT=new AtomicBoolean();
    private static long lastAttempt;
    private ErrorReportClient(){}
    static ReportScreen view(Runnable close){
        return new ReportScreen(new ReportScreen.Actions(){
            private ReportPayload prepared;
            public List<String> review(String description){
                ClientPlatform platform=ClientPlatform.get();SpotifyService spotify=platform.spotify();
                String premium=spotify.reportPremium();
                prepared=new ReportPayload(ReportPayload.VERSION,platform.playerName(),premium,platform.reportPlatform(),platform.reportVersion(),description,ReportDiagnostics.snapshot()).normalized();
                List<String> lines=new ArrayList<>();
                lines.add("Jogador: "+prepared.player());lines.add("Spotify Premium: "+switch(prepared.premium()){
                    case "PREMIUM"->"Sim";case "NON_PREMIUM"->"Não";default->"Não verificado";
                });lines.add("Versão: "+prepared.platform()+" / "+prepared.modVersion());
                lines.add("");lines.add("Relato: "+prepared.description());lines.add("");
                lines.addAll(Arrays.asList(prepared.diagnosticsText().split("\\n",-1)));
                return List.copyOf(lines);
            }
            public void send(Consumer<String> result){
                ReportPayload snapshot=prepared;prepared=null;
                if(snapshot==null){result.accept("Revise o relatório novamente.");return;}
                submit(snapshot,result);
            }
            public void close(){prepared=null;close.run();}
        });
    }
    private static void submit(ReportPayload report,Consumer<String> result){
        String origin=RoomDeployment.coordinatorUrl();
        if(origin.isBlank()){result.accept("Serviço de relatórios não configurado.");return;}
        synchronized(ErrorReportClient.class){
            long now=System.nanoTime();
            if(IN_FLIGHT.get()||lastAttempt!=0&&now-lastAttempt<60_000_000_000L){result.accept("Aguarde um minuto antes de outro envio.");return;}
            lastAttempt=now;IN_FLIGHT.set(true);
        }
        try{WORKER.execute(()->{
            String message;
            try{message=post(origin,report);}
            catch(Exception ex){message="Envio não confirmado. Sem reenvio automático.";}
            finally{IN_FLIGHT.set(false);}
            String feedback=message;ClientPlatform.get().execute(()->result.accept(feedback));
        });}catch(RejectedExecutionException e){IN_FLIGHT.set(false);result.accept("Serviço de relatórios indisponível.");}
    }
    private static String post(String origin,ReportPayload report)throws Exception{
        URI base=URI.create(origin);URI uri=base.resolve("/v1/report");
        if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null)throw new IllegalArgumentException("HTTPS required");
        byte[] bytes=JSON.toJson(report).getBytes(StandardCharsets.UTF_8);
        if(bytes.length>ReportPayload.MAX_BYTES)throw new IllegalArgumentException("Report limit");
        HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection();
        c.setConnectTimeout(8000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(bytes.length);
        c.setRequestProperty("Content-Type","application/json; charset=utf-8");
        try{
            try(var output=c.getOutputStream()){output.write(bytes);}
            int status=c.getResponseCode();
            return switch(status){
                case 204 -> "Relatório enviado à equipe.";
                case 429 -> "Limite de envio atingido. Tente mais tarde.";
                case 404,503 -> "Serviço de relatórios indisponível.";
                default -> "Falha no envio. Sem reenvio automático.";
            };
        }finally{c.disconnect();}
    }
    static void notice(){
        if(ReportDiagnostics.pollNotice(System.nanoTime()))ClientPlatform.get().notice("Erro no Spotify Mod. Use /spotify report para revisar e enviar um diagnóstico.");
    }
}
