package com.saymuc.spotifymod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spotify.clienttoken.data.v0.Connectivity;
import com.spotify.clienttoken.http.v0.ClientToken;
import com.spotify.extendedmetadata.EntityExtensionDataOuterClass;
import com.spotify.extendedmetadata.ExtendedMetadata;
import com.spotify.extendedmetadata.ExtensionKindOuterClass;
import com.spotify.metadata.Metadata;
import com.spotify.playlist4.Playlist4ApiProto;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import xyz.gianlu.librespot.Version;
import xyz.gianlu.librespot.core.Session;
import xyz.gianlu.librespot.dealer.ApiClient;
import xyz.gianlu.librespot.mercury.MercuryRequests;
import xyz.gianlu.librespot.metadata.PlaylistId;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.saymuc.spotifymod.client.SpotifyService.artists;
import static com.saymuc.spotifymod.client.SpotifyService.coverUrl;

/** Spotify browsing adapter. Calls are synchronous; SpotifyService schedules them off the playback thread. */
final class SpotifyBrowser {
    private final OkHttpClient httpClient = new OkHttpClient();

    void clear() { clientTokenCache = null; }
	LookupResult<SearchItem> library(Session active) throws Exception {
		List<SearchItem> items = new ArrayList<>();
		// Both parallel to items (appended together with it): the raw owner id, and the track URI
		// standing in for a playlist with no cover of its own ("" when it has one, or has no tracks).
		List<String> owners = new ArrayList<>();
		List<String> fallbacks = new ArrayList<>();
		var root = rootlistPlaylists(active);
		List<String> playlistUris = root.items();
        var catalog=PlaylistCatalog.load(playlistUris,uri->{
            var playlist=retryRead(active,()->active.api().getPlaylist(PlaylistId.fromUri(uri)));
            String name=playlist.getAttributes().getName(),owner=playlist.getOwnerUsername();
            String cover=coverUrl(playlist.getAttributes().getPicture());
            return new PlaylistCatalog.Entry(new SearchItem(uri,name.isBlank()?"Playlist":name,owner,cover),
                    owner,cover.isEmpty()?firstTrackUri(playlist):"");
        },(uri,ex)->CoreLog.LOGGER.warn("Could not load playlist {} after bounded attempts",uri,ex));
        for(var entry:catalog.entries()){
            items.add(entry.item());owners.add(entry.owner());fallbacks.add(entry.fallback());
        }
        boolean partial=root.status()!=LookupResult.Status.SUCCESS||catalog.partial();
        if(catalog.enrich()){
            addOwnerNames(active,items,owners);
            try{if(!addFallbackCovers(active,items,fallbacks))partial=true;}
            catch(Exception ex){CoreLog.LOGGER.warn("Could not load fallback covers",ex);partial=true;}
        }
		return new LookupResult<>(items, partial ? LookupResult.Status.PARTIAL : LookupResult.Status.SUCCESS);
	}

	/**
	 * A playlist's owner comes back as an account id, which for many accounts is a run of random
	 * characters ("31gn6z3o3jwc..."). Resolves each distinct owner to its readable display name —
	 * one call per distinct owner, not per playlist — so every row shows a name. Your own playlists
	 * show "Você". An owner that cannot be resolved keeps its id.
	 */
	private void addOwnerNames(Session active, List<SearchItem> items, List<String> owners) {
		Map<String, String> names = new HashMap<>();
		for (String owner : owners) {
			if (names.containsKey(owner)) continue;
			names.put(owner, owner.isBlank() ? "Playlist" : ownerName(active, owner));
		}
		for (int i = 0; i < items.size(); i++) {
			SearchItem item = items.get(i);
			String name = names.get(owners.get(i));
            if(owners.get(i).isEmpty()&&item.subtitle().equals("Clique para tentar abrir novamente"))continue;
			if (name != null && !name.equals(item.subtitle()))
				items.set(i, new SearchItem(item.uri(), item.title(), name, item.imageUrl()));
		}
	}

	/** The account's display name for a playlist owner, or the id itself when it has none. */
	private String ownerName(Session active, String owner) {
		if (owner.equals(active.username())) return "Você";
		try {
			JsonObject profile = active.api().getUserProfile(owner, null, null);
			if (profile.has("name") && !profile.get("name").isJsonNull()) {
				String name = profile.get("name").getAsString();
				if (!name.isBlank()) return name;
			}
		} catch (Exception ex) {
			CoreLog.LOGGER.warn("Could not resolve Spotify user {}", owner, ex);
		}
		return owner;
	}

	/** The first playable track's URI in a playlist, or "" when it holds none. */
	static String firstTrackUri(Playlist4ApiProto.SelectedListContent playlist) {
		for (Playlist4ApiProto.Item item : playlist.getContents().getItemsList())
			if (item.getUri().startsWith("spotify:track:")) return item.getUri();
		return "";
	}

	/**
	 * A Spotify-generated playlist (a daylist, DJ, "top songs"...) carries no cover picture, and no
	 * internal endpoint serves one. Spotify itself falls back to the first track's album art, so we
	 * do too, giving every library row an image. Cover lookups are grouped into bounded batches.
	 */
	private boolean addFallbackCovers(Session active, List<SearchItem> items, List<String> fallbacks) throws Exception {
		if (fallbacks.stream().allMatch(String::isEmpty)) return true;
		Map<String, Metadata.Track> tracks = tracksMetadata(active, fallbacks);
		for (int i = 0; i < items.size(); i++) {
			SearchItem item = items.get(i);
			Metadata.Track track = tracks.get(fallbacks.get(i));
			if (item.imageUrl().isEmpty() && track != null)
				items.set(i, new SearchItem(item.uri(), item.title(), item.subtitle(),
						SpotifyService.albumCoverUrl(track.getAlbum(),"")));
		}
		return fallbacks.stream().allMatch(uri -> uri.isEmpty() || tracks.containsKey(uri));
	}

	/** The playlist URIs of the account's rootlist, in the user's own order. */
	private LookupResult<String> rootlistPlaylists(Session active) throws Exception {
		return PlaylistPages.read(offset -> readPage(active,
				"/playlist/v2/user/" + active.username() + "/rootlist", offset), "spotify:playlist:");
	}

    private <T> T retryRead(Session active,java.util.concurrent.Callable<T> read) throws Exception {
        return TransientRetry.read(()->{
            try{return read.call();}
            catch(ApiClient.StatusCodeException ex){var failure=new TransientRetry.HttpFailure(ex.code);failure.initCause(ex);throw failure;}
        },()->!active.reconnecting(),Thread::sleep);
    }

    private PlaylistPages.Page readPage(Session active,String endpoint,int offset) throws Exception {
        return retryRead(active,()->{
            // ApiClient.send's last argument is retry count, NOT timeout.
            try(Response resp=active.api().send("GET",endpoint+"?from="+offset+"&length="+PlaylistPages.PAGE_SIZE,Headers.of(),null)){
                if(!resp.isSuccessful())throw new TransientRetry.HttpFailure(resp.code());
                ResponseBody body=resp.body();
                if(body==null)throw new IOException("Spotify playlist has no body");
                var data=Playlist4ApiProto.SelectedListContent.parseFrom(body.byteStream());
                if(!data.hasContents())throw new IOException("Spotify playlist has no contents");
                var contents=data.getContents();
                return new PlaylistPages.Page(contents.getPos(),contents.getTruncated(),
                        hexRevision(data),contents.getItemsList().stream().map(Playlist4ApiProto.Item::getUri).toList());
            }
        });
    }

	private static String hexRevision(Playlist4ApiProto.SelectedListContent data) {
		return SpotifyService.hex(data.getRevision().toByteArray());
	}

	LookupResult<String> playlistUris(Session active,String playlistUri) throws Exception {
		return PlaylistPages.read(offset -> readPage(active,
				"/playlist/v2/playlist/" + PlaylistId.fromUri(playlistUri).id(), offset), "spotify:track:");
	}

	LookupResult<SearchItem> playlistTracks(Session active, String playlistUri) throws Exception {
		var pages = playlistUris(active,playlistUri);
		List<String> uris = pages.items();
		if (uris.isEmpty()) return new LookupResult<>(List.of(), pages.status());

		// Re-read in playlist order: a playlist may legitimately contain the same track twice.
		Map<String, Metadata.Track> tracks = tracksMetadata(active, uris);
		List<SearchItem> items = new ArrayList<>();
		for (String uri : uris) {
			Metadata.Track track = tracks.get(uri);
			if (track != null)
				items.add(new SearchItem(uri, track.getName(), artists(track), SpotifyService.albumCoverUrl(track.getAlbum(),""),track.getDuration()));
		}
		if (items.isEmpty()) return LookupResult.failure();
		return new LookupResult<>(items, pages.status() == LookupResult.Status.SUCCESS && items.size() == uris.size()
				? LookupResult.Status.SUCCESS : LookupResult.Status.PARTIAL);
	}

    SearchItem trackMetadata(Session session,String uri)throws Exception{
        var track=tracksMetadata(session,List.of(uri)).get(uri);
        return track==null?null:new SearchItem(uri,track.getName(),artists(track),SpotifyService.albumCoverUrl(track.getAlbum(),""),track.getDuration());
    }

    String trackArtwork(Session session,String uri,String excludedUrl){
        var track=tracksMetadata(session,List.of(uri)).get(uri);
        return track==null?"":SpotifyService.albumCoverUrl(track.getAlbum(),excludedUrl);
    }

	/** Bounded metadata calls; a failed batch must not discard successful batches. */
	private Map<String, Metadata.Track> tracksMetadata(Session active, List<String> trackUris) {
		Map<String, Metadata.Track> tracks = new HashMap<>();
		for (List<String> batch : PlaylistPages.batches(trackUris)) {
			try {
				var request = ExtendedMetadata.BatchedEntityRequest.newBuilder();
				for (String uri : batch)
					request.addEntityRequest(ExtendedMetadata.EntityRequest.newBuilder()
							.setEntityUri(uri)
							.addQuery(ExtendedMetadata.ExtensionQuery.newBuilder()
									.setExtensionKind(ExtensionKindOuterClass.ExtensionKind.TRACK_V4).build())
							.build());
				var response = retryRead(active,()->active.api().getExtendedMetadata(request.build()));
				for (var array : response.getExtendedMetadataList())
					for (var data : array.getExtensionDataList()) {
						if (!data.hasExtensionData() || !batch.contains(data.getEntityUri())) continue;
						try {
							tracks.put(data.getEntityUri(), Metadata.Track.parseFrom(data.getExtensionData().getValue()));
						} catch (Exception ex) {
							// One unreadable entry must not drop the rest.
						}
					}
			} catch (Exception ex) {
				CoreLog.LOGGER.warn("Could not load Spotify metadata batch", ex);
                if(TransientRetry.status(ex)==429||ex instanceof InterruptedException)break;
			}
		}
		return tracks;
	}

	/**
	 * The legacy searchview endpoint now answers HTTP 400, so search goes through Pathfinder, the
	 * GraphQL service Spotify's own clients use. Persisted queries are addressed by an operation
	 * name plus the sha256 of the query document, which Spotify rotates.
	 * shortcut: if Spotify rebuilds a query the hash goes stale and Pathfinder answers 412; copy the
	 * new hashes from devgianlu/go-librespot daemon/search.go and update them here.
	 */
	private static final String PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v2/query";
	private static final String SPOTIFY_UA = "Spotify/127700358 Win32/0 (minecraft-spotify-mod)";
	private static final String SPOTIFY_APP_VERSION = "1.3.6.1858.gc66299947cb4";

	LookupResult<SearchItem> search(Session active, String query) throws Exception {
		String token = active.tokens().get();
		String clientToken = clientToken(active);
		List<LookupResult<SearchItem>> parts = TABS.parallelStream()
				.map(tab -> searchInto(token, clientToken, query, tab))
				.toList();
		return LookupResult.combine(parts);
	}

	private record Tab(String op, String hash, String section, boolean itemLevel, String label) {
	}

	private static final List<Tab> TABS = List.of(
			new Tab("searchTracks", "b02683192a98dde7966b5e6655a79eeb62713eab703eda9902c932818dd52751", "tracksV2", true, "Faixa"),
			new Tab("searchAlbums", "202cb3305e31e5a0767ba7925f28bd728cf8f8b0217e6da43909056071cd70e9", "albumsV2", false, "Álbum"),
			new Tab("searchPlaylists", "d520014e748f9ea44f7707d8df1819867ac1205e8b7f3e28f22fe5fc858921b1", "playlists", false, "Playlist"),
			new Tab("searchArtists", "7bf95d754fdbe32c8b161fbbe54d1ae50974900df4dce4c8f1afcbcad153224d", "artists", false, "Artista"));

	/** Each tab reports its own success or failure, preserving other valid results. */
    private LookupResult<SearchItem> searchInto(String token, String clientToken, String query, Tab tab) {
        try {
            return parseSearchResponse(pathfinder(token, clientToken, tab.op(), tab.hash(), query),
                    tab.section(), tab.itemLevel(), tab.label());
        } catch (Exception ex) {
            CoreLog.LOGGER.warn("Spotify search '{}' failed", tab.op(), ex);
            return LookupResult.failure();
        }
    }

    /** Parse live response shape independently of transport; missing response is not an empty result. */
    static LookupResult<SearchItem> parseSearchResponse(JsonObject response, String sectionName,
                                                       boolean itemLevel, String label) {
        List<SearchItem> out = new ArrayList<>();
        JsonObject section = digObject(response, "data", "searchV2", sectionName);
        if (section == null || !section.has("items") || !section.get("items").isJsonArray())
            return LookupResult.failure();
        for (JsonElement element : section.getAsJsonArray("items")) {
            JsonObject wrapper = itemLevel ? digObject(element, "item") : asObject(element);
            JsonObject data = digObject(wrapper, "data");
            if (data == null) continue;
            String uri = str(data, "uri");
            if (uri.isEmpty()) continue;
            out.add(new SearchItem(uri, str(data, "name"), subtitle(data, label), image(data),duration(data)));
        }
        JsonArray errors = digArray(response, "errors");
        return errors == null ? LookupResult.success(out)
                : new LookupResult<>(out, LookupResult.Status.PARTIAL);
    }

	private static long duration(JsonObject data){
        try {
            JsonObject duration=digObject(data,"duration");
            if(duration!=null&&duration.has("totalMilliseconds"))return duration.get("totalMilliseconds").getAsLong();
        }catch(RuntimeException ignored){}
        return 0;
    }

    private JsonObject pathfinder(String token, String clientToken, String op, String hash, String query) throws IOException {
		JsonObject variables = new JsonObject();
		variables.addProperty("searchTerm", query);
		variables.addProperty("offset", 0);
		variables.addProperty("limit", 20);
		variables.addProperty("numberOfTopResults", 20);
		variables.addProperty("includeAudiobooks", true);
		variables.addProperty("includeAuthors", true);
		variables.addProperty("includePreReleases", false);
		variables.addProperty("includeEpisodeContentRatingsV2", true);

		JsonObject persistedQuery = new JsonObject();
		persistedQuery.addProperty("version", 1);
		persistedQuery.addProperty("sha256Hash", hash);

		JsonObject extensions = new JsonObject();
		extensions.add("persistedQuery", persistedQuery);

		JsonObject body = new JsonObject();
		body.add("variables", variables);
		body.addProperty("operationName", op);
		body.add("extensions", extensions);

		Request.Builder request = new Request.Builder().url(PATHFINDER_URL)
				.header("Authorization", "Bearer " + token)
				.header("User-Agent", SPOTIFY_UA)
				.header("Content-Type", "application/json;charset=UTF-8")
				.header("Accept", "application/json")
				.header("app-platform", "WebPlayer")
				.header("spotify-app-version", SPOTIFY_APP_VERSION)
				.header("Origin", "https://open.spotify.com")
				.header("Referer", "https://open.spotify.com/")
				.header("Accept-Language", "pt-BR");
		if (clientToken != null) request.header("client-token", clientToken);
		request.post(RequestBody.create(body.toString(), MediaType.get("application/json;charset=UTF-8")));

		try (Response resp = httpClient.newCall(request.build()).execute()) {
			ResponseBody responseBody = resp.body();
			String text = responseBody == null ? "" : responseBody.string();
			if (resp.code() != 200)
				throw new IOException("Pathfinder " + op + " failed: HTTP " + resp.code());
			return JsonParser.parseString(text).getAsJsonObject();
		}
	}

	/**
	 * A client token from {@code clienttoken.spotify.com}, sent with Pathfinder requests, exactly
	 * as librespot's ApiClient obtains it for its own calls. Cached; null when it could not be
	 * fetched, in which case the request is sent without the header.
	 */
	private record CachedToken(Session session, String token) {}
	private volatile CachedToken clientTokenCache;

	private String clientToken(Session active) {
		CachedToken cached = clientTokenCache;
		if (cached != null && cached.session() == active) return cached.token();
		try {
			ClientToken.ClientTokenRequest request = ClientToken.ClientTokenRequest.newBuilder()
					.setRequestType(ClientToken.ClientTokenRequestType.REQUEST_CLIENT_DATA_REQUEST)
					.setClientData(ClientToken.ClientDataRequest.newBuilder()
							.setClientId(MercuryRequests.KEYMASTER_CLIENT_ID)
							.setClientVersion(Version.versionNumber())
							.setConnectivitySdkData(Connectivity.ConnectivitySdkData.newBuilder()
									.setDeviceId(active.deviceId())
									.setPlatformSpecificData(Connectivity.PlatformSpecificData.newBuilder()
											.setWindows(Connectivity.NativeWindowsData.newBuilder()
													.setSomething1(10).setSomething3(21370).setSomething4(2)
													.setSomething6(9).setSomething7(332).setSomething8(34404)
													.setSomething10(true).build())
											.build())
									.build())
							.build())
					.build();
			Request http = new Request.Builder().url("https://clienttoken.spotify.com/v1/clienttoken")
					.header("Accept", "application/x-protobuf")
					.post(ApiClient.protoBody(request)).build();
			try (Response resp = httpClient.newCall(http).execute()) {
				ResponseBody body = resp.body();
				if (resp.code() == 200 && body != null) {
					String token = ClientToken.ClientTokenResponse.parseFrom(body.byteStream())
                        .getGrantedToken().getToken();
                    if (!token.isBlank()) {
                        clientTokenCache = new CachedToken(active, token);
                        return token;
                    }
				}
			}
		} catch (Exception ex) {
			CoreLog.LOGGER.warn("Could not obtain a Spotify client token; searching without it", ex);
		}
		return null;
	}

	/** What shows under the title: the artists, the playlist owner, or just the result type. */
	static String subtitle(JsonObject data, String label) {
		JsonArray artists = digArray(data, "artists", "items");
		if (artists != null) {
			StringBuilder names = new StringBuilder();
			for (JsonElement element : artists) {
				String name = str(digObject(element, "profile"), "name");
				if (!name.isEmpty()) {
					if (names.length() > 0) names.append(", ");
					names.append(name);
				}
			}
			if (names.length() > 0) return names.toString();
		}
		String owner = str(digObject(data, "ownerV2", "data"), "username");
		return owner.isEmpty() ? label : owner;
	}

	/** Where each result type hides its cover: album art for tracks/albums, avatar for artists. */
	private static final String[] IMAGE_PATHS = {
			"coverArt.sources", "albumOfTrack.coverArt.sources", "albumOfTrack.data.coverArt.sources",
			"visuals.avatarImage.sources", "images.items.0.sources"
	};

    static String image(JsonObject data) {
        for(String path:IMAGE_PATHS){
            JsonArray sources=digArray(data,path);
            if(sources==null)continue;
            String best="",first="";
            int bestWidth=Integer.MAX_VALUE;
            for(JsonElement element:sources){
                JsonObject source=asObject(element);
                if(source==null)continue;
                String url=str(source,"url");
                if(url.isBlank())continue;
                if(first.isEmpty())first=url;
                int width=Integer.MAX_VALUE;
                try{if(source.has("width"))width=source.get("width").getAsInt();}catch(RuntimeException ignored){}
                if(width>=64&&width<bestWidth){bestWidth=width;best=url;}
            }
            if(!first.isEmpty())return best.isEmpty()?first:best;
        }
        return "";
    }

	private static String str(JsonObject obj, String key) {
		if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return "";
		try {
			return obj.get(key).getAsString();
		} catch (RuntimeException ex) {
			return "";
		}
	}

	private static JsonObject asObject(JsonElement element) {
		return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
	}

	/** Walks dotted keys, where a numeric segment indexes an array (e.g. {@code images.items.0.sources}). */
	private static JsonElement dig(JsonElement root, String path) {
		JsonElement current = root;
		for (String key : path.split("\\.")) {
			if (current == null) return null;
			if (current.isJsonArray()) {
				try {
					current = current.getAsJsonArray().get(Integer.parseInt(key));
				} catch (RuntimeException ex) {
					return null;
				}
			} else if (current.isJsonObject()) {
				current = current.getAsJsonObject().get(key);
			} else {
				return null;
			}
		}
		return current;
	}

	private static JsonObject digObject(JsonElement root, String... path) {
		return asObject(dig(root, String.join(".", path)));
	}

	private static JsonArray digArray(JsonElement root, String... path) {
		JsonElement element = dig(root, String.join(".", path));
		return element != null && element.isJsonArray() && !element.getAsJsonArray().isEmpty()
				? element.getAsJsonArray() : null;
	}

}
