package com.saymuc.spotifymod.client;

import com.google.gson.Gson;
import com.saymuc.spotifymod.report.ReportDiagnostics;
import com.saymuc.spotifymod.report.ReportLog;
import com.saymuc.spotifymod.report.ReportPayload;
import com.saymuc.spotifymod.report.ReportProof;
import com.saymuc.spotifymod.report.ReportSendGate;
import com.saymuc.spotifymod.ui.screens.report.ReportScreen;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** One in-flight request, no automatic retries, no webhook or secret in the distributed client. */
final class ErrorReportClient {
    private static final Gson JSON=new Gson();
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"spotify-error-report");t.setDaemon(true);return t;});
    private static final ReportSendGate SEND_GATE=new ReportSendGate();
    private ErrorReportClient(){}
    static ReportScreen view(Runnable close,java.util.function.ToIntFunction<String> measure){
        return new ReportScreen(new ReportScreen.Actions(){
            private ReportPayload prepared;
            public void review(String description,boolean includeLog,Consumer<List<String>> done){
                ClientPlatform platform=ClientPlatform.get();
                String premium=platform.spotify().reportPremium(),player=platform.playerName(),loader=platform.reportPlatform(),version=platform.reportVersion();
                var events=ReportDiagnostics.snapshot();var dir=platform.gameDir();
                WORKER.execute(()->{
                    String log="",logStatus=includeLog?"latest.log não encontrado ou vazio.":"latest.log não incluído.";
                    if(includeLog)try{log=ReportLog.read(dir);if(!log.isEmpty())logStatus="latest.log: trecho recente filtrado (até 96 KiB).";}
                    catch(Exception ex){logStatus="Não foi possível ler latest.log.";}
                    try{
                        ReportPayload snapshot=new ReportPayload(ReportPayload.VERSION,player,premium,loader,version,description,events,log).normalized();
                        List<String> lines=new ArrayList<>();
                        lines.add("Jogador: "+snapshot.player());lines.add("Spotify Premium: "+switch(snapshot.premium()){
                            case "PREMIUM"->"Sim";case "NON_PREMIUM"->"Não";default->"Não verificado";
                        });lines.add("Versão: "+snapshot.platform()+" / "+snapshot.modVersion());
                        lines.add("");lines.add("Relato: "+snapshot.description());lines.add("");
                        lines.addAll(Arrays.asList(snapshot.diagnosticsText().split("\\n",-1)));
                        lines.add(logStatus);if(!snapshot.latestLog().isEmpty())lines.addAll(Arrays.asList(snapshot.latestLog().split("\\n",-1)));
                        platform.execute(()->{prepared=snapshot;done.accept(List.copyOf(lines));});
                    }catch(RuntimeException ex){platform.execute(()->done.accept(null));}
                });
            }
            public void send(Consumer<String> result){
                ReportPayload snapshot=prepared;prepared=null;
                if(snapshot==null){result.accept("Revise o relatório novamente.");return;}
                submit(snapshot,result);
            }
            public void close(){prepared=null;close.run();}
        },measure);
    }
    private static void submit(ReportPayload report,Consumer<String> result){
        String origin=RoomDeployment.coordinatorUrl();
        if(origin.isBlank()){result.accept("Serviço de relatórios não configurado.");return;}
        long remaining=SEND_GATE.begin(System.nanoTime());
        if(remaining!=0){result.accept(remaining<0?"Já existe um envio em andamento.":"Aguarde "+remaining+" s antes de enviar.");return;}
        try{WORKER.execute(()->{
            String message;
            try{message=post(origin,report);}
            catch(Exception ex){message="Envio não confirmado. Sem reenvio automático.";}
            finally{SEND_GATE.finish();}
            String feedback=message;ClientPlatform.get().execute(()->result.accept(feedback));
        });}catch(RejectedExecutionException e){SEND_GATE.finish();result.accept("Serviço de relatórios indisponível.");}
    }
    private static String post(String origin,ReportPayload report)throws Exception{
        URI base=URI.create(origin);URI uri=base.resolve("/v1/report");
        if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null)throw new IllegalArgumentException("HTTPS required");
        byte[] bytes=JSON.toJson(report).getBytes(StandardCharsets.UTF_8);
        if(bytes.length>ReportPayload.MAX_BYTES)throw new IllegalArgumentException("Report limit");
        String digest=ReportProof.hash(bytes);
        String ticket=challenge(base.resolve("/v1/report/challenge"),digest);
        if(ticket==null)return "Serviço de relatórios indisponível.";
        String proof=ReportProof.solve(ticket);
        HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection();
        c.setConnectTimeout(8000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(bytes.length);
        c.setRequestProperty("Content-Type","application/json; charset=utf-8");
        c.setRequestProperty(ReportProof.DIGEST,digest);
        c.setRequestProperty(ReportProof.TICKET,ticket);
        c.setRequestProperty(ReportProof.PROOF,proof);
        try{
            try(var output=c.getOutputStream()){output.write(bytes);}
            int status=c.getResponseCode();
            return switch(status){
                case 204 -> "Relatório enviado à equipe.";
                case 403 -> "Autorização expirada. Revise novamente.";
                case 429 -> "Limite de envio atingido. Tente mais tarde.";
                case 404,503 -> "Serviço de relatórios indisponível.";
                default -> "Falha no envio. Sem reenvio automático.";
            };
        }finally{c.disconnect();}
    }
    private static String challenge(URI uri,String digest)throws Exception{
        HttpURLConnection c=(HttpURLConnection)uri.toURL().openConnection();
        c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);
        c.setRequestMethod("GET");c.setRequestProperty(ReportProof.DIGEST,digest);
        try{
            if(c.getResponseCode()!=200)return null;
            // Fixed bound; do not trust a proxy or an arbitrary response body.
            try(var in=c.getInputStream()){
                byte[] bytes=in.readNBytes(201);
                String ticket=new String(bytes,StandardCharsets.US_ASCII);
                return ReportProof.isTicket(ticket)?ticket:null;
            }
        }finally{c.disconnect();}
    }
    static void notice(){
        if(ReportDiagnostics.pollNotice(System.nanoTime()))ClientPlatform.get().notice("Erro no Spotify Mod. Use /spotify report para revisar e enviar um diagnóstico.");
    }
}
