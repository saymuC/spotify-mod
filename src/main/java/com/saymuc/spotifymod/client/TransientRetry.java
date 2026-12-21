package com.saymuc.spotifymod.client;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;

/** Only idempotent reads, with bounded backoff; never repeatedly hit rate limits or auth failures. */
final class TransientRetry {
    static final int MAX_ATTEMPTS=3;
    static final class HttpFailure extends IOException {
        final int status;
        HttpFailure(int status){super("Spotify respondeu HTTP "+status);this.status=status;}
    }
    @FunctionalInterface interface Sleep { void delay(long millis) throws InterruptedException; }
    static int status(Exception error){return error instanceof HttpFailure h?h.status:0;}
    static boolean retryable(Exception error){
        int code=status(error);
        return code==408||code==502||code==503||code==504||
                error instanceof SocketTimeoutException||error instanceof SocketException||
                error instanceof InterruptedIOException&&"timeout".equalsIgnoreCase(error.getMessage());
    }
    static <T> T read(Callable<T> request,BooleanSupplier active,Sleep sleep) throws Exception {
        for(int attempt=1;;attempt++){
            if(!active.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedException("Spotify desconectado");
            try{return request.call();}
            catch(Exception ex){
                if(attempt>=MAX_ATTEMPTS||!retryable(ex)||!active.getAsBoolean()||Thread.currentThread().isInterrupted())throw ex;
                sleep.delay(attempt==1?350:900);
            }
        }
    }
}
