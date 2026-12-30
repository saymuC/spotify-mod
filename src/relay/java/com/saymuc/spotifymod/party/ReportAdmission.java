package com.saymuc.spotifymod.party;

import com.saymuc.spotifymod.report.ReportProof;
import com.saymuc.spotifymod.report.ReportRateGate;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Stateless signed tickets; only consumed tickets occupy bounded memory. Key is server-process-only. */
final class ReportAdmission {
    private static final int MAX_USED=128;
    private final SecureRandom random=new SecureRandom();
    private final byte[] key=new byte[32];
    private final Map<String,Long> used=new HashMap<>();
    private final ReportRateGate gate=new ReportRateGate();
    ReportAdmission(){random.nextBytes(key);}
    String issue(String digest,long now){
        if(!ReportProof.isHash(digest))throw new IllegalArgumentException("Invalid digest");
        byte[] nonce=new byte[16];random.nextBytes(nonce);
        String data=(now+ReportProof.TICKET_MS)+"."+HexFormat.of().formatHex(nonce)+"."+digest;
        return data+"."+HexFormat.of().formatHex(sign(data));
    }
    private byte[] sign(String data){
        try{
            Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.US_ASCII));
        }catch(GeneralSecurityException e){throw new IllegalStateException(e);}
    }
    private static long expires(String ticket){return Long.parseLong(ticket.substring(0,ticket.indexOf('.')));}
    private void expire(long now){used.values().removeIf(expiry->expiry<=now);}
    synchronized boolean verify(String ticket,String digest,String proof,long now){
        if(!ReportProof.isTicket(ticket)||!ReportProof.isHash(digest))return false;
        try{
            String[] parts=ticket.split("\\.",-1);long expiry=expires(ticket);
            if(expiry<=now||expiry-now>ReportProof.TICKET_MS||!parts[2].equals(digest))return false;
            String data=ticket.substring(0,ticket.lastIndexOf('.'));
            if(!MessageDigest.isEqual(sign(data),HexFormat.of().parseHex(parts[3])))return false;
            expire(now);
            return !used.containsKey(ticket)&&ReportProof.verify(ticket,proof);
        }catch(IllegalArgumentException e){return false;}
    }
    /** Call only after proof, hash and payload validation. Atomic replay prevention and delivery quota. */
    synchronized boolean claim(String ticket,String source,long now){
        expire(now);
        long expiry=expires(ticket);
        if(expiry<=now||used.size()>=MAX_USED||used.containsKey(ticket)||!gate.allow(source,now))return false;
        used.put(ticket,expiry);return true;
    }
}
