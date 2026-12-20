package com.saymuc.spotifymod.client;

/** Library status stays truthful even while a filter is edited during loading. */
final class LibraryView {
    static String status(boolean loading, LookupResult.Status result, boolean empty, boolean noMatches) {
        if (loading) return "Carregando suas playlists...";
        if (result == LookupResult.Status.FAILED) return "Falha ao carregar biblioteca.";
        if (result == LookupResult.Status.PARTIAL) return "Biblioteca parcial. Algumas playlists falharam.";
        if (!noMatches) return "";
        return empty ? "Nenhuma playlist encontrada." : "Nenhuma playlist com esse nome.";
    }
}
