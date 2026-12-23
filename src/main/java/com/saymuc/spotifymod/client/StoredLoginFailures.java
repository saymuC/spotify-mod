package com.saymuc.spotifymod.client;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ProtocolException;
import java.net.SocketTimeoutException;
import java.nio.file.FileSystemException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

/** Do not retry invalid credentials, permanent TLS/file errors or cancelled work. */
final class StoredLoginFailures {
    private StoredLoginFailures(){}
    static boolean retryable(Exception failure){
        return failure instanceof IOException
            && !(failure instanceof FileNotFoundException||failure instanceof FileSystemException
                ||failure instanceof SSLHandshakeException||failure instanceof SSLPeerUnverifiedException
                ||failure instanceof ProtocolException)
            && (!(failure instanceof InterruptedIOException)||failure instanceof SocketTimeoutException)
            && !Thread.currentThread().isInterrupted();
    }
}
