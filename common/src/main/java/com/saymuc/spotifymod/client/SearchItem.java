package com.saymuc.spotifymod.client;

/**
 * One row of a search result or of the library. {@code uri} is what a click acts on (a track
 * plays, an album/artist loads as context, a library playlist is opened), {@code imageUrl} is the
 * thumbnail's public CDN URL. {@code title}/{@code subtitle} are the name and the artist or owner.
 */
public record SearchItem(String uri, String title, String subtitle, String imageUrl, long durationMs) {
    public SearchItem(String uri,String title,String subtitle,String imageUrl){this(uri,title,subtitle,imageUrl,0);}
}
