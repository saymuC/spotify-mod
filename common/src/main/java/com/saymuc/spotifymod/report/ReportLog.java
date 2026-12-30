package com.saymuc.spotifymod.report;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.regex.Pattern;

/** Reads only the current game instance's latest.log, never archives, credentials or symlinks. */
public final class ReportLog {
    public static final int MAX_LOG_BYTES=96*1024, MAX_LINES=1200;
    private static final int READ_LIMIT=192*1024;
    private static final Pattern PRIVATE_LINE=Pattern.compile("(?i)(?:\\[CHAT\\]|\\[.*?chat.*?\\]|(?:^|\\s)(?:chat|whisper|tellraw|private message|mensagem privada)\\s*[:>]|(?:access|refresh|session|oauth|auth|spotify|client)[_ -]?(?:token|secret|key|password|credential)|authorization|bearer|cookie|credentials?|password|senha|webhook|(?:\\btoken|\\bpin)\\s*[:=]|(?:connecting to|connected to)\\s|/(?:login|register|msg|tell|w)\\s|api[_ -]?key|device[_ -]?id|(?:join|room)[_ -]?pin)");
    private static final Pattern URL=Pattern.compile("(?i)(?:[a-z][a-z0-9+.-]*://|www\\.)[^\\s]+");
    private static final Pattern EMAIL=Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern IPV4=Pattern.compile("(?<![\\w])(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d+)?(?![\\w])");
    private static final Pattern IPV6=Pattern.compile("(?i)(?<![\\w])(?:[a-f0-9]{0,4}:){3,}[a-f0-9:]{0,39}");
    private static final Pattern UUID=Pattern.compile("(?i)\\b[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\\b");
    private static final Pattern PATH=Pattern.compile("(?i)(?:[a-z]:[\\\\/]|/(?:home|users|var|tmp|mnt|workspace|storage)/)[^\\r\\n]*");
    private static final Pattern LONG_SECRET=Pattern.compile("(?<![\\w.$])(?=[A-Za-z0-9_+/=-]{28,}(?![\\w.$]))(?=[A-Za-z0-9_+/=-]*[0-9])[A-Za-z0-9_+/=-]{28,}");
    private static final Pattern CONTROLS=Pattern.compile("[\\p{Cc}\\p{Cf}&&[^\\n\\t]]");
    private ReportLog(){}
    public static String read(Path gameDirectory)throws IOException{
        Path dir=gameDirectory.resolve("logs"),log=dir.resolve("latest.log");
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)||!Files.isRegularFile(log,LinkOption.NOFOLLOW_LINKS))return "";
        try(FileChannel channel=FileChannel.open(log,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
            long size=channel.size(),start=Math.max(0,size-READ_LIMIT);
            ByteBuffer data=ByteBuffer.allocate((int)(size-start));
            channel.position(start);
            while(data.hasRemaining()&&channel.read(data)>0){}
            String raw=new String(data.array(),0,data.position(),StandardCharsets.UTF_8);
            if(start>0){int newline=raw.indexOf('\n');raw=newline<0?"":raw.substring(newline+1);}
            return sanitize(raw);
        }
    }
    /** Reapplied on ingress; output is bounded in UTF-8 and preserves stack traces and timestamps. */
    public static String sanitize(String raw){
        if(raw==null||raw.isEmpty())return "";
        if(raw.length()>READ_LIMIT){raw=raw.substring(raw.length()-READ_LIMIT);int i=raw.indexOf('\n');raw=i<0?"":raw.substring(i+1);}
        StringBuilder out=new StringBuilder();int bytes=0;
        String[] lines=raw.replace("\r\n","\n").replace('\r','\n').split("\n",-1);
        // Traverse newest to oldest, retaining whole lines without quadratic front insertion.
        java.util.ArrayDeque<String> kept=new java.util.ArrayDeque<>();
        for(int i=lines.length-1;i>=0;i--){
            String line=CONTROLS.matcher(lines[i]).replaceAll("");
            if(line.isEmpty()&&i==lines.length-1)continue;
            if(line.length()>4096)line="[linha longa omitida]";
            else if(PRIVATE_LINE.matcher(line).find())line="[linha potencialmente privada omitida]";
            else {
                for(Pattern pattern:new Pattern[]{URL,EMAIL,IPV4,IPV6,UUID,PATH,LONG_SECRET})line=pattern.matcher(line).replaceAll("[removido]");
            }
            int n=line.getBytes(StandardCharsets.UTF_8).length+1;
            if(bytes+n>MAX_LOG_BYTES||kept.size()>=MAX_LINES)break;
            kept.addFirst(line);bytes+=n;
        }
        for(String line:kept)out.append(line).append('\n');
        return out.toString();
    }
}
