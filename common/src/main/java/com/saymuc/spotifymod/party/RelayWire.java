package com.saymuc.spotifymod.party;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.net.URI;

/** Relay is independent of Fabric and carries only room metadata. The identity is derived
 * from a private per-endpoint bearer token; Minecraft names are display names, not proof. */
public final class RelayWire {
    private RelayWire(){}
    public static final int MAX_REQUEST=8192;
    public record Request(String name, RoomProtocol.Command command,boolean premium,String scope){
        public Request(String name,RoomProtocol.Command command,boolean premium){this(name,command,premium,"");}
        public Request {scope=scope!=null&&scope.matches("[a-f0-9]{64}")?scope:"";}
    }
    public static String multiplayerScope(String address){
        if(address==null||address.isBlank())return "";
        String a=address.strip().toLowerCase(java.util.Locale.ROOT);
        if(a.startsWith("[")){int end=a.indexOf(']');if(end<0)return "";if(end==a.length()-1)a+=":25565";}
        else if(a.indexOf(':')<0)a+=":25565";
        else if(a.indexOf(':')!=a.lastIndexOf(':'))a="["+a+"]:25565";
        return scope("server:"+a);
    }
    public static String scope(String server){
        return server==null||server.isBlank()?"":HexFormat.of().formatHex(digest("minecraft-room-scope-v1\n"+server));
    }
    public record Response(UUID epoch,RoomProtocol.Snapshot snapshot){}
    public static URI endpoint(String input){
        URI u=URI.create(input.strip());
        String host=u.getHost(),path=u.getPath();
        boolean loopback="localhost".equalsIgnoreCase(host)||"127.0.0.1".equals(host)||"[::1]".equals(host);
        if(host==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null
                ||!("https".equalsIgnoreCase(u.getScheme())||loopback&&"http".equalsIgnoreCase(u.getScheme()))
                ||!(path==null||path.isEmpty()||path.equals("/")))throw new IllegalArgumentException("Use HTTPS (HTTP somente localhost), sem caminho.");
        return URI.create(u.getScheme().toLowerCase(java.util.Locale.ROOT)+"://"+u.getRawAuthority()+"/v1/room");
    }
    static byte[] digest(String input){
        try{return MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    public static String token(String seed,URI endpoint){return HexFormat.of().formatHex(digest(seed+"\n"+endpoint));}
    public static UUID identity(String token){
        if(token==null||!token.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid identity");
        var bytes=java.nio.ByteBuffer.wrap(digest(token));
        return new UUID(bytes.getLong(),bytes.getLong());
    }
}

