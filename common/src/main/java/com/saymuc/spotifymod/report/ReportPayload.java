package com.saymuc.spotifymod.report;

import java.util.*;
import java.util.regex.Pattern;

/** Strict, versioned wire format. Optional bounded, sanitized latest.log snapshot. */
public record ReportPayload(int version,String player,String premium,String platform,String modVersion,
                            String description,List<Diagnostic> diagnostics,String latestLog) {
    public ReportPayload(int version,String player,String premium,String platform,String modVersion,String description,List<Diagnostic> diagnostics){
        this(version,player,premium,platform,modVersion,description,diagnostics,"");
    }
    public static final int VERSION=1, MAX_BYTES=640*1024, MAX_DESCRIPTION=700, MAX_EVENTS=16;
    public enum Event { LOGIN, CONNECTION, PLAYBACK, LOOKUP, CONFIG, ROOM_CONNECTION, ROOM_AUDIO, OPERATION }
    public record Diagnostic(long time,String event,String exception,List<String> frames) {}
    private static final Pattern URL=Pattern.compile("(?i)(?:https?://|www\\.)[^\\s]+");
    private static final Pattern SECRET=Pattern.compile("(?i)\\b(?:authorization|bearer|token|password|senha|secret|chave|pin|cookie|credentials?)\\s*(?:[:=]\\s*|\\s+)[^\\s,;]+");
    private static final Pattern EMAIL=Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern IP=Pattern.compile("(?<![\\w])(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d+)?(?![\\w])|(?i)(?<![\\w])(?:[a-f0-9]{0,4}:){2,}[a-f0-9:]{0,39}");
    private static final Pattern UUID=Pattern.compile("(?i)\\b[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\\b");
    private static final Pattern TOKEN=Pattern.compile("[A-Za-z0-9_+/=-]{24,}");
    private static final Pattern PATH=Pattern.compile("(?i)(?:[a-z]:[\\\\/]|/(?:home|users|var|tmp|mnt|workspace)/)[^\\s]+");
    public static String cleanDescription(String value){
        if(value==null)return "";
        String s=limit(value,MAX_DESCRIPTION*2).replaceAll("[\\p{Cc}\\p{Cf}]"," ");
        for(Pattern p:new Pattern[]{URL,SECRET,EMAIL,IP,UUID,TOKEN,PATH})s=p.matcher(s).replaceAll("[removido]");
        return limit(s.strip(),MAX_DESCRIPTION);
    }
    private static String limit(String s,int max){
        if(s==null)return "";
        return s.substring(0,s.offsetByCodePoints(0,Math.min(max,s.codePointCount(0,s.length()))));
    }
    private static boolean match(String s,String regex){return s!=null&&s.matches(regex);}
    public ReportPayload normalized(){
        if(version!=VERSION)throw new IllegalArgumentException("unsupported version");
        String name=match(player,"[A-Za-z0-9_]{1,16}")?player:"Jogador";
        String product=match(premium,"PREMIUM|NON_PREMIUM|UNKNOWN")?premium:"UNKNOWN";
        String loader=match(platform,"FABRIC_1\\.21\\.11|FORGE_1\\.8\\.9")?platform:"UNKNOWN";
        String mod=match(modVersion,"[0-9A-Za-z.+_-]{1,40}")?modVersion:"unknown";
        String text=cleanDescription(description);
        if(text.isBlank())throw new IllegalArgumentException("description required");
        List<Diagnostic> events=new ArrayList<>();
        if(diagnostics!=null)for(Diagnostic d:diagnostics){
            if(events.size()>=MAX_EVENTS)break;
            if(d==null||d.time()<0||d.time()>4102444800000L||!match(d.event(),"LOGIN|CONNECTION|PLAYBACK|LOOKUP|CONFIG|ROOM_CONNECTION|ROOM_AUDIO|OPERATION"))continue;
            String type=d.exception()!=null&&d.exception().length()<=120&&match(d.exception(),"[A-Za-z_$][A-Za-z0-9_$]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*)+")?d.exception():"";
            List<String> frames=new ArrayList<>();
            if(d.frames()!=null)for(String frame:d.frames()){
                if(frames.size()>=4)break;
                if(match(frame,"com\\.saymuc\\.spotifymod\\.[A-Za-z0-9_.$]+#[A-Za-z0-9_$<>]+:[0-9]{1,7}")&&frame.length()<=180)frames.add(frame);
            }
            events.add(new Diagnostic(d.time(),d.event(),type,List.copyOf(frames)));
        }
        return new ReportPayload(VERSION,name,product,loader,mod,text,List.copyOf(events),ReportLog.sanitize(latestLog));
    }
    public String diagnosticsText(){
        StringBuilder text=new StringBuilder("Diagnóstico estruturado do Spotify Mod\n");
        if(diagnostics.isEmpty())text.append("Nenhum evento registrado nesta sessão.\n");
        for(Diagnostic d:diagnostics){
            text.append(java.time.Instant.ofEpochMilli(d.time())).append(" ").append(d.event());
            if(!d.exception().isEmpty())text.append(" ").append(d.exception());
            text.append('\n');
            for(String frame:d.frames())text.append("  ").append(frame).append('\n');
        }
        return text.toString();
    }
}
