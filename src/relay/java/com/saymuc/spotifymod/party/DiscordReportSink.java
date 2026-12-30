package com.saymuc.spotifymod.party;

import com.google.gson.Gson;
import com.saymuc.spotifymod.report.ReportPayload;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** The secret exists only in server process configuration. Fixed Discord origin, no redirects. */
final class DiscordReportSink implements ReportEndpoint.Sink {
    private static final Gson GSON=new Gson();
    private final URI webhook;
    private DiscordReportSink(URI webhook){this.webhook=webhook;}
    static DiscordReportSink fromEnvironment(String value){
        if(value==null||value.isBlank())return null;
        try{
            URI uri=URI.create(value.strip());
            if(!"https".equals(uri.getScheme())||!"discord.com".equalsIgnoreCase(uri.getHost())||
                uri.getPort()!=-1||uri.getUserInfo()!=null||uri.getRawQuery()!=null||uri.getRawFragment()!=null||
                !uri.getRawPath().matches("/api/webhooks/[0-9]{16,22}/[A-Za-z0-9_-]{40,150}"))return null;
            return new DiscordReportSink(uri);
        }catch(RuntimeException e){return null;}
    }
    private static String escape(String value){
        return value.replace("\\","\\\\").replace("*","\\*").replace("_","\\_").replace("~","\\~")
            .replace("`","\\`").replace("|","\\|").replace("[","\\[").replace("]","\\]").replace(">","\\>");
    }
    static String embed(ReportPayload r){
        String premium=switch(r.premium()){
            case "PREMIUM" -> "Sim (informado pelo cliente)";
            case "NON_PREMIUM" -> "Não (informado pelo cliente)";
            default -> "Não verificado / desconectado";
        };
        var fields=List.of(
            Map.of("name","Jogador Minecraft","value",escape(r.player()),"inline",true),
            Map.of("name","Spotify Premium","value",premium,"inline",true),
            Map.of("name","Versão","value",escape(r.platform()+" / mod "+r.modVersion()),"inline",false),
            Map.of("name","Eventos de diagnóstico","value",String.valueOf(r.diagnostics().size()),"inline",true),
            Map.of("name","Log recente","value",r.latestLog().isEmpty()?"Não incluído":(r.latestLog().getBytes(StandardCharsets.UTF_8).length+" bytes · filtrado"),"inline",true));
        var card=Map.of("title","Relatório de erro · Spotify Mod","description",escape(r.description()),
            "color",0x1ED760,"fields",fields,"timestamp",Instant.now().toString(),
            "footer",Map.of("text","Relato voluntário • dados informados pelo cliente"));
        var attachments=new ArrayList<Map<String,Object>>();attachments.add(Map.of("id",0,"filename","diagnostico.txt"));
        if(!r.latestLog().isEmpty())attachments.add(Map.of("id",1,"filename","latest.log"));
        return GSON.toJson(Map.of("embeds",List.of(card),"allowed_mentions",Map.of("parse",List.of()),"attachments",attachments));
    }
    @Override public boolean send(ReportPayload report)throws IOException{
        String boundary="spotify-"+UUID.randomUUID();
        byte[] data=multipart(report,boundary);
        if(data.length>160*1024)return false;
        // wait=true ensures Discord returns success only after creating the message.
        HttpURLConnection c=(HttpURLConnection)URI.create(webhook+"?wait=true").toURL().openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(3500);c.setReadTimeout(5000);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setFixedLengthStreamingMode(data.length);
        c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
        try{
            try(OutputStream out=c.getOutputStream()){out.write(data);}
            int status=c.getResponseCode();return status>=200&&status<300;
        }finally{c.disconnect();}
    }
    static byte[] multipart(ReportPayload report,String boundary){
        ByteArrayOutputStream body=new ByteArrayOutputStream();
        add(body,"--"+boundary+"\r\nContent-Disposition: form-data; name=\"payload_json\"\r\nContent-Type: application/json; charset=utf-8\r\n\r\n");
        add(body,embed(report));add(body,"\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"files[0]\"; filename=\"diagnostico.txt\"\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n");
        add(body,report.diagnosticsText());
        if(!report.latestLog().isEmpty()){
            add(body,"\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"files[1]\"; filename=\"latest.log\"\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n");
            add(body,report.latestLog());
        }
        add(body,"\r\n--"+boundary+"--\r\n");return body.toByteArray();
    }
    private static void add(ByteArrayOutputStream out,String text){out.writeBytes(text.getBytes(StandardCharsets.UTF_8));}
}
