package com.saymuc.spotifymod.client;

/**
 * One row of a search result. {@code uri} is what gets loaded on click (a track plays, an
 * album/playlist/artist loads its context), {@code imageUrl} is the thumbnail's public CDN URL.
 */
public record SearchItem(String uri, String title, String subtitle, String imageUrl) {
}
