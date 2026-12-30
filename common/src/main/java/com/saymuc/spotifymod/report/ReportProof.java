package com.saymuc.spotifymod.report;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.DigestException;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

/** Public proof-of-work protocol. Not a client credential or identity attestation. */
public final class ReportProof {
    public static final String DIGEST="X-Report-Digest", TICKET="X-Report-Ticket", PROOF="X-Report-Proof";
    public static final long TICKET_MS=90_000L;
    private static final int MAX_COUNTER=1<<22;
    private ReportProof(){}
    private static MessageDigest sha(){
        try{return MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    public static String hash(byte[] body){return HexFormat.of().formatHex(sha().digest(body));}
    public static boolean isHash(String s){return s!=null&&s.matches("[a-f0-9]{64}");}
    public static boolean isTicket(String s){
        return s!=null&&s.length()<=200&&s.matches("-?[0-9]{1,19}\\.[a-f0-9]{32}\\.[a-f0-9]{64}\\.[a-f0-9]{64}");
    }
    private static boolean work(MessageDigest digest,byte[] ticket,byte[] counter,byte[] hash,int n){
        counter[0]=(byte)(n>>>24);counter[1]=(byte)(n>>>16);counter[2]=(byte)(n>>>8);counter[3]=(byte)n;
        digest.update(ticket);
        digest.update(counter);
        try{digest.digest(hash,0,hash.length);}catch(DigestException e){throw new IllegalStateException(e);}
        // 18 leading zero bits. Verification requires just one SHA-256.
        return hash[0]==0&&hash[1]==0&&(hash[2]&0xc0)==0;
    }
    public static boolean verify(String ticket,String proof){
        if(!isTicket(ticket)||proof==null||!proof.matches("[0-9]{1,7}"))return false;
        int n=Integer.parseInt(proof);
        return n<MAX_COUNTER&&work(sha(),ticket.getBytes(StandardCharsets.US_ASCII),new byte[4],new byte[32],n);
    }
    /** Called only by the background report worker after explicit consent; fixed CPU and time budget. */
    public static String solve(String ticket){
        if(!isTicket(ticket))throw new IllegalArgumentException("Invalid ticket");
        var digest=sha();byte[] data=ticket.getBytes(StandardCharsets.US_ASCII),counter=new byte[4],hash=new byte[32];
        long start=System.nanoTime();
        for(int n=0;n<MAX_COUNTER;n++){
            if((n&1023)==0&&(Thread.currentThread().isInterrupted()||System.nanoTime()-start>=TimeUnit.SECONDS.toNanos(12)))
                throw new IllegalStateException("Proof deadline");
            if(work(digest,data,counter,hash,n))return Integer.toString(n);
        }
        throw new IllegalStateException("Proof budget");
    }
}
