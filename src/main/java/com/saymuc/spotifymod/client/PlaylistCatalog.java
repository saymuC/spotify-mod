package com.saymuc.spotifymod.client;

import java.util.ArrayList;
import java.util.List;

/** Preserve rootlist order, even when an individual playlist's metadata is unavailable. */
final class PlaylistCatalog {
    record Entry(SearchItem item,String owner,String fallback) {}
    record Result(List<Entry> entries,boolean partial,boolean enrich) {}
    @FunctionalInterface interface Fetch {Entry fetch(String uri) throws Exception;}
    @FunctionalInterface interface Failure {void report(String uri,Exception error);}
    static Result load(List<String> uris,Fetch fetch,Failure failure){
        var entries=new ArrayList<Entry>();
        boolean partial=false,available=true;
        int consecutive=0;
        for(String uri:uris){
            if(available){
                try{entries.add(fetch.fetch(uri));consecutive=0;continue;}
                catch(Exception ex){
                    partial=true;failure.report(uri,ex);
                    if(TransientRetry.status(ex)==429||ex instanceof InterruptedException||++consecutive>=3)available=false;
                }
            }
            entries.add(new Entry(new SearchItem(uri,"Playlist indisponível · "+uri.substring(Math.max(0,uri.length()-6)),"Clique para tentar abrir novamente",""),"",""));
        }
        return new Result(List.copyOf(entries),partial,!partial||available);
    }
}
