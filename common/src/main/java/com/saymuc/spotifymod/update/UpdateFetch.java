package com.saymuc.spotifymod.update;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Fixed first-party metadata URL, bounded read, no redirects and no user-specific request data. */
public final class UpdateFetch {
    public static final String URL="https://raw.githubusercontent.com/saymuC/spotify-mod/main/distribution/updates.json";
    private UpdateFetch(){}
    public static String fetch()throws IOException{return fetch(URL);}
    public static String fetchPreview()throws IOException{return fetch(URL.replace("updates.json","updates-preview.json"));}
    private static String fetch(String url)throws IOException{
        HttpURLConnection connection=(HttpURLConnection)new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(4000);connection.setReadTimeout(4000);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept","application/json");
        connection.setRequestProperty("User-Agent","Spotify-Mod-Update/1");
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Update catalog unavailable");
            if(connection.getContentLength()>32768)throw new IOException("Update catalog too large");
            long start=System.nanoTime();
            try(InputStream input=connection.getInputStream()){
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                byte[] buffer=new byte[4096];int n;
                while((n=input.read(buffer))!=-1){
                    if(data.size()+n>32768||System.nanoTime()-start>TimeUnit.SECONDS.toNanos(8))throw new IOException("Update catalog limit exceeded");
                    data.write(buffer,0,n);
                }
                return new String(data.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{connection.disconnect();}
    }
}
