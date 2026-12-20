package com.saymuc.spotifymod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.protobuf.ByteString;
import com.spotify.clienttoken.data.v0.Connectivity;
import com.spotify.clienttoken.http.v0.ClientToken;
import com.spotify.extendedmetadata.EntityExtensionDataOuterClass;
import com.spotify.extendedmetadata.ExtendedMetadata;
import com.spotify.extendedmetadata.ExtensionKindOuterClass;
import com.spotify.metadata.Metadata;
import com.spotify.playlist4.Playlist4ApiProto;
import com.saymuc.spotifymod.SpotifyMod;
import net.minecraft.client.Minecraft;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import xyz.gianlu.librespot.Version;
import xyz.gianlu.librespot.audio.MetadataWrapper;
import xyz.gianlu.librespot.core.OAuth;
import xyz.gianlu.librespot.core.Session;
import xyz.gianlu.librespot.dealer.ApiClient;
import xyz.gianlu.librespot.mercury.MercuryRequests;
import xyz.gianlu.librespot.metadata.PlayableId;
import xyz.gianlu.librespot.metadata.PlaylistId;
import xyz.gianlu.librespot.player.Player;
import xyz.gianlu.librespot.player.PlayerConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Wraps librespot-java: logs in with the user's real Spotify account (Spotify Connect)
 * and plays audio through the local sound mixer.
 *
 * <p>Every librespot call is serialised on a single daemon thread ({@code spotify-worker}); the UI
 * never blocks the render thread. Callbacks from those calls run back on the render thread via
 * {@link Minecraft#execute}. Playback info is published as an immutable {@link PlaybackState}.
 */
public final class SpotifyService {
	/** Must match the redirect URI librespot's own {@code oauth()} uses for this client ID. */
	private static final String OAUTH_REDIRECT = "http://127.0.0.1:5588/login";

	private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "spotify-worker");
		t.setDaemon(true);
		return t;
	});

	/**
	 * Covers download on their own thread. A playlist queues dozens of them, and putting that queue
	 * on the playback worker would stall play/pause for seconds right after opening a playlist.
	 */
	private final ExecutorService imageWorker = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "spotify-images");
		t.setDaemon(true);
		return t;
	});

	/**
	 * Search, library, playlist and lyric lookups: plain HTTP that can take seconds. Kept off
	 * {@link #worker} so a slow request never sits in front of a play/pause/seek command.
	 */
	private final ExecutorService http = Executors.newFixedThreadPool(2, r -> {
		Thread t = new Thread(r, "spotify-http");
		t.setDaemon(true);
		return t;
	});

	private final File stateDir;
	private final AtomicReference<PlaybackState> state = new AtomicReference<>(PlaybackState.EMPTY);
	/**
	 * A plain HTTP client. {@code session.client()} gzips every request body and adds
	 * {@code Content-Encoding: gzip}, which api-partner's pathfinder refuses with HTTP 415.
	 */
	private final OkHttpClient httpClient = new OkHttpClient();
	/** The URI whose cover is being fetched, render thread only. */
	private String pendingCover = "";
	/** Synced lyrics of the current track; the worker writes it, the UI reads it. */
	private final AtomicReference<Lyrics> lyrics = new AtomicReference<>(Lyrics.NONE);
	/** The track the lyrics were last requested for, so the lookup runs once per track. */
	private volatile String lyricsUri = "";
	private volatile Session session;
	private volatile Player player;
	private volatile String displayName;
	private volatile boolean shuffle;
	/** Image URLs whose bytes are already being fetched, render thread only. */
	private final Set<String> pendingImages = new HashSet<>();

	public SpotifyService(File stateDir) {
		this.stateDir = stateDir;
		// librespot writes credentials.json/cache here; the game won't create the folder for us.
		if (!stateDir.exists() && !stateDir.mkdirs())
			SpotifyMod.LOGGER.warn("Could not create Spotify state directory: {}", stateDir);
	}

	/** The latest playback snapshot, safe to read from the render thread. */
	public PlaybackState state() {
		return state.get();
	}

	public boolean isConnected() {
		return player != null;
	}

	/** The account's display name, or {@code null} before a successful login. */
	public String displayName() {
		return displayName;
	}

	/**
	 * Refreshes the playback position from the player's local clock. Called every client tick: it is
	 * a cheap local read, not a librespot call, so it stays off the worker.
	 *
	 * <p>librespot only moves its clock when it decodes an audio buffer, so raw reads arrive in
	 * bursts: driving anything straight from them makes the lyrics and the bar step. The playhead
	 * published here advances at real time between reads and eases toward the reported value, which
	 * slides instead of jumping. A jump of more than 1.5s (a seek, a new track) is followed exactly.
	 */
	public void tick() {
		Player p = player;
		if (p == null) return;
		int reported;
		try { reported = p.time(); }
		catch (RuntimeException ex) {
			if (p == player) SpotifyMod.LOGGER.debug("Spotify clock unavailable", ex);
			return;
		}
		if (p != player) return;
		if (reported >= 0) {
			PlaybackState snapshot = state.get();
			boolean advancing = snapshot.playing() && !snapshot.buffering();
			// The state itself is shared with the worker, so the filter lives beside it.
			synchronized (playhead) {
				long position = playhead.update(reported, advancing, System.nanoTime());
				state.updateAndGet(s -> s.withPosition(position));
			}
		}
		ensureCover();
	}

	/** The position the UI shows, which is smoother than what librespot reports. */
	private final Playhead playhead = new Playhead();

	/**
	 * The position to draw at this very frame. {@link #tick()} only refreshes it once per client
	 * tick, so this fills in the time since then; the lyrics and the progress bar animate off it so
	 * they glide every frame instead of stepping at the tick rate.
	 */
	public long framePositionMs() {
		synchronized (playhead) {
			long position = playhead.sample(System.nanoTime());
			long duration = state.get().durationMs();
			return duration > 0 ? Math.min(position, duration) : position;
		}
	}

	private void anchorPlayhead(long positionMs) {
		synchronized (playhead) {
			playhead.anchor(positionMs, System.nanoTime());
		}
	}

	/**
	 * Fetches the current track's cover once, on the worker, and registers it as a texture on the
	 * render thread. Skips URIs already cached and the one currently in flight.
	 */
	private void ensureCover() {
		PlaybackState snapshot = state.get();
		String uri = snapshot.uri();
		// librespot only answers with the cover once the track's metadata has arrived; asking before
		// that returns null and would be remembered as "this track has no cover" forever.
		if (uri.isEmpty() || snapshot.coverId().isEmpty()
				|| CoverTextures.has(uri) || uri.equals(pendingCover)) return;
		pendingCover = uri;
		submit(() -> {
			Player p = player;
			byte[] bytes = null;
			if (p != null && uri.equals(state.get().uri())) {
				try {
					// Re-encode off the render thread, like the list thumbnails.
					bytes = CoverTextures.toPng(p.currentCoverImage());
				} catch (Exception ex) { // RuntimeException too: pendingCover must never get stuck
					SpotifyMod.LOGGER.warn("Could not fetch Spotify cover for {}", uri, ex);
				}
			}
			byte[] result = bytes;
			Minecraft.getInstance().execute(() -> {
				// Drop the bytes if the track moved on while we fetched; the next tick re-requests.
				try {
					if (uri.equals(state.get().uri())) CoverTextures.put(uri, result);
				} finally {
					if (uri.equals(pendingCover)) pendingCover = "";
				}
			});
			return null;
		}, null);
	}

	/**
	 * Looks up the current track's synced lyrics once per track, on the worker. Called from the UI
	 * every frame: it costs a string comparison until the track changes.
	 */
	public void ensureLyrics() {
		PlaybackState snapshot = state.get();
		String uri = snapshot.uri();
		// LRCLIB is searched by name, so wait until the track metadata is in.
		if (uri.isEmpty() || uri.equals(lyricsUri)
				|| snapshot.title().isEmpty() || snapshot.artist().isEmpty()) return;
		lyricsUri = uri;
		lyrics.set(Lyrics.NONE.withUri(uri));
		String artist = snapshot.artist();
		String title = snapshot.title();
		long duration = snapshot.durationMs();
		http.execute(() -> {
			Lyrics fetched = Lyrics.fetch(uri, artist, title, duration);
			// Two lookups can now run together; drop one that a newer track has overtaken.
			Minecraft.getInstance().execute(() -> {
				if (uri.equals(lyricsUri) && uri.equals(state.get().uri())) lyrics.set(fetched);
			});
		});
	}

	/** The lyrics of the current track (or of the previous one, briefly). Render thread only. */
	public Lyrics lyrics() {
		return lyrics.get();
	}

	/**
	 * Logs in, reusing stored credentials if present. On a fresh login the caller's
	 * {@code onAuthUrl} is invoked with the authorization URL that the user must open, so the UI
	 * can show it (librespot only logs it to the console, which a shipped mod doesn't have).
	 * {@code onComplete} is called back on the render thread with {@code null} on success.
	 */
	public void login(Consumer<String> onAuthUrl, Consumer<Exception> onComplete) {
		submit(() -> {
			loginBlocking(onAuthUrl);
			return null;
		}, onComplete);
	}

	/** Connects using credentials from a previous login. {@code onComplete} runs on the render thread. */
	public void loginStored(Consumer<Exception> onComplete) {
		submit(() -> {
			loginStoredBlocking();
			return null;
		}, onComplete);
	}

	public void play(String input, Consumer<Exception> onComplete) {
		submit(() -> {
			Player p = readyPlayer();
			String uri = toUri(input);
			// A load clears librespot's track list on its queue thread; starting a second one while
			// the first is still loading makes it read an empty list and crash. Wait for it to settle.
			awaitIdleLoad();
			beginLoad();
			// Keep the user's shuffle choice when starting something new.
			try {
				p.load(uri, true, shuffle);
			} catch (RuntimeException ex) {
				endLoad();
				throw ex;
			}
			return null;
		}, onComplete);
	}

	/** Search failures and partial results are distinct from a successful empty response. */
	public void search(String query, Consumer<LookupResult<SearchItem>> onResult) {
		submitLookup(active -> doSearch(active, query), onResult);
	}

	@FunctionalInterface
	private interface Lookup {
		LookupResult<SearchItem> run(Session active) throws Exception;
	}

	private void submitLookup(Lookup lookup, Consumer<LookupResult<SearchItem>> onResult) {
		Session active = session;
		http.execute(() -> {
			LookupResult<SearchItem> result;
			try {
				result = active == null || active != session
						? LookupResult.failure() : lookup.run(active);
			} catch (Exception ex) {
				SpotifyMod.LOGGER.warn("Spotify lookup failed", ex);
				result = LookupResult.failure();
			}
			LookupResult<SearchItem> answer = result;
			Minecraft.getInstance().execute(() ->
					onResult.accept(active == session ? answer : LookupResult.failure()));
		});
	}

	/**
	 * The user's playlists, delivered on the render thread. The list comes from the account's
	 * rootlist — what Spotify's own "Sua biblioteca" shows — not from the user profile: the profile
	 * only carries the public playlists, so anyone with private ones saw just a few of them.
	 *
	 * <p>The rootlist holds nothing but URIs, so every playlist is then read for its name and cover.
	 * A playlist that fails is skipped instead of failing the whole library, and one with no cover
	 * of its own falls back to its first track's album art, so no row is left blank.
	 */
	public void library(Consumer<LookupResult<SearchItem>> onResult) {
		submitLookup(this::doLibrary, onResult);
	}

	private LookupResult<SearchItem> doLibrary(Session active) throws Exception {
		List<SearchItem> items = new ArrayList<>();
		// Both parallel to items (appended together with it): the raw owner id, and the track URI
		// standing in for a playlist with no cover of its own ("" when it has one, or has no tracks).
		List<String> owners = new ArrayList<>();
		List<String> fallbacks = new ArrayList<>();
		List<String> playlistUris = rootlistPlaylists(active);
		for (String uri : playlistUris) {
			try {
				Playlist4ApiProto.SelectedListContent playlist =
						active.api().getPlaylist(PlaylistId.fromUri(uri));
				String name = playlist.getAttributes().getName();
				String owner = playlist.getOwnerUsername();
				String cover = coverUrl(playlist.getAttributes().getPicture());
				owners.add(owner);
				fallbacks.add(cover.isEmpty() ? firstTrackUri(playlist) : "");
				items.add(new SearchItem(uri, name.isBlank() ? "Playlist" : name, owner, cover));
			} catch (Exception ex) {
				SpotifyMod.LOGGER.warn("Could not load playlist {}", uri, ex);
			}
		}
		if (!playlistUris.isEmpty() && items.isEmpty()) return LookupResult.failure();
		addOwnerNames(active, items, owners);
		boolean partial = items.size() != playlistUris.size();
		try {
			addFallbackCovers(active, items, fallbacks);
		} catch (Exception ex) {
			SpotifyMod.LOGGER.warn("Could not load fallback covers", ex);
			partial = true;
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
			SpotifyMod.LOGGER.warn("Could not resolve Spotify user {}", owner, ex);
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
	 * do too, giving every library row an image. All the cover lookups are one batched call.
	 */
	private void addFallbackCovers(Session active, List<SearchItem> items, List<String> fallbacks) throws Exception {
		if (fallbacks.stream().allMatch(String::isEmpty)) return;
		Map<String, Metadata.Track> tracks = tracksMetadata(active, fallbacks);
		for (int i = 0; i < items.size(); i++) {
			SearchItem item = items.get(i);
			Metadata.Track track = tracks.get(fallbacks.get(i));
			if (item.imageUrl().isEmpty() && track != null)
				items.set(i, new SearchItem(item.uri(), item.title(), item.subtitle(),
						coverUrl(track.getAlbum().getCoverGroup())));
		}
	}

	/** The playlist URIs of the account's rootlist, in the user's own order. */
	private List<String> rootlistPlaylists(Session active) throws Exception {
		List<String> uris = new ArrayList<>();
		try (Response resp = active.api().send("GET",
				"/playlist/v2/user/" + active.username() + "/rootlist", Headers.of(), null, 15000)) {
			ResponseBody body = resp.body();
			if (!resp.isSuccessful() || body == null)
				throw new IOException("Spotify rootlist answered HTTP " + resp.code());
			Playlist4ApiProto.SelectedListContent rootlist =
					Playlist4ApiProto.SelectedListContent.parseFrom(body.byteStream());
			for (Playlist4ApiProto.Item item : rootlist.getContents().getItemsList())
				// Folders and "start" entries live in the rootlist too; only playlists can be opened.
				if (item.getUri().startsWith("spotify:playlist:")) uris.add(item.getUri());
		}
		return uris;
	}

	/**
	 * A playlist's tracks, delivered on the render thread. The playlist itself comes back as proto
	 * carrying nothing but item URIs, so names, artists and covers are fetched for all of them in a
	 * single batched extended-metadata call. Anything that is not a track (an episode, a local
	 * file) is skipped, and the playlist's own order is kept, duplicate tracks included.
	 */
	public void playlistTracks(String playlistUri, Consumer<LookupResult<SearchItem>> onResult) {
		submitLookup(active -> doPlaylistTracks(active, playlistUri), onResult);
	}

	private LookupResult<SearchItem> doPlaylistTracks(Session active, String playlistUri) throws Exception {
		Playlist4ApiProto.SelectedListContent list =
				active.api().getPlaylist(PlaylistId.fromUri(playlistUri));

		List<String> uris = new ArrayList<>();
		for (Playlist4ApiProto.Item item : list.getContents().getItemsList())
			if (item.getUri().startsWith("spotify:track:")) uris.add(item.getUri());
		if (uris.isEmpty()) return LookupResult.success(List.of());

		// Re-read in playlist order: the response order is not guaranteed, and a playlist may
		// legitimately contain the same track twice.
		Map<String, Metadata.Track> tracks = tracksMetadata(active, uris);
		List<SearchItem> items = new ArrayList<>();
		for (String uri : uris) {
			Metadata.Track track = tracks.get(uri);
			if (track != null)
				items.add(new SearchItem(uri, track.getName(), artists(track),
						coverUrl(track.getAlbum().getCoverGroup())));
		}
		if (items.isEmpty()) return LookupResult.failure();
		return new LookupResult<>(items, items.size() == uris.size()
				? LookupResult.Status.SUCCESS : LookupResult.Status.PARTIAL);
	}

	/** Track metadata (TRACK_V4) for the given URIs in a single batched call, keyed by URI. */
	private Map<String, Metadata.Track> tracksMetadata(Session active, List<String> trackUris) throws Exception {
		Map<String, Metadata.Track> tracks = new HashMap<>();
		ExtendedMetadata.BatchedEntityRequest.Builder request =
				ExtendedMetadata.BatchedEntityRequest.newBuilder();
		boolean any = false;
		for (String uri : trackUris) {
			if (uri.isEmpty()) continue;
			any = true;
			request.addEntityRequest(ExtendedMetadata.EntityRequest.newBuilder()
					.setEntityUri(uri)
					.addQuery(ExtendedMetadata.ExtensionQuery.newBuilder()
							.setExtensionKind(ExtensionKindOuterClass.ExtensionKind.TRACK_V4).build())
					.build());
		}
		if (!any) return tracks;

		ExtendedMetadata.BatchedExtensionResponse response =
				active.api().getExtendedMetadata(request.build());
		for (ExtendedMetadata.EntityExtensionDataArray array : response.getExtendedMetadataList())
			for (EntityExtensionDataOuterClass.EntityExtensionData data : array.getExtensionDataList()) {
				if (!data.hasExtensionData()) continue;
				try {
					tracks.put(data.getEntityUri(), Metadata.Track.parseFrom(data.getExtensionData().getValue()));
				} catch (Exception ex) {
					// one unreadable entry must not drop the rest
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

	private LookupResult<SearchItem> doSearch(Session active, String query) throws Exception {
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
		List<SearchItem> out = new ArrayList<>();
		try {
			JsonObject response = pathfinder(token, clientToken, tab.op(), tab.hash(), query);
			JsonObject section = digObject(response, "data", "searchV2", tab.section());
			if (section == null || !section.has("items") || !section.get("items").isJsonArray())
				throw new IOException("Missing search result section");
			for (JsonElement element : section.getAsJsonArray("items")) {
				JsonObject wrapper = tab.itemLevel() ? digObject(element, "item") : asObject(element);
				JsonObject data = digObject(wrapper, "data");
				if (data == null) continue;
				String uri = str(data, "uri");
				if (uri.isEmpty()) continue;
				out.add(new SearchItem(uri, str(data, "name"), subtitle(data, tab.label()), image(data)));
			}
			JsonArray errors = digArray(response, "errors");
			return errors == null ? LookupResult.success(out)
					: new LookupResult<>(out, LookupResult.Status.PARTIAL);
		} catch (Exception ex) {
			SpotifyMod.LOGGER.warn("Spotify search '{}' failed", tab.op(), ex);
			return LookupResult.failure();
		}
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
                        if (active == session) clientTokenCache = new CachedToken(active, token);
                        return token;
                    }
				}
			}
		} catch (Exception ex) {
			SpotifyMod.LOGGER.warn("Could not obtain a Spotify client token; searching without it", ex);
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
			"coverArt.sources", "albumOfTrack.coverArt.sources",
			"visuals.avatarImage.sources", "images.items.0.sources"
	};

	static String image(JsonObject data) {
		JsonArray sources = null;
		for (String path : IMAGE_PATHS) {
			sources = digArray(data, path);
			if (sources != null) break;
		}
		if (sources == null) return "";
		String best = "";
		int bestWidth = Integer.MAX_VALUE;
		String first = "";
		for (JsonElement element : sources) {
			JsonObject source = asObject(element);
			if (source == null) continue;
			String url = str(source, "url");
			if (url.isEmpty()) continue;
			if (first.isEmpty()) first = url;
			int width = source.has("width") && source.get("width").isJsonPrimitive()
					? source.get("width").getAsInt() : Integer.MAX_VALUE;
			if (width >= 64 && width < bestWidth) {
				bestWidth = width;
				best = url;
			}
		}
		return best.isEmpty() ? first : best;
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

	/**
	 * Downloads an image (public Spotify CDN URL) on the worker and registers it as a texture,
	 * keyed by the URL so the list can look it up while rendering.
	 */
	public void loadImage(String url) {
		if (url == null || url.isBlank() || CoverTextures.has(url) || !pendingImages.add(url)) return;
		imageWorker.execute(() -> {
			byte[] png = null;
			try (Response resp = httpClient.newCall(new Request.Builder().url(url).build()).execute()) {
				// The JPEG -> PNG re-encode happens here, off the render thread.
				if (resp.isSuccessful() && resp.body() != null)
					png = CoverTextures.toPng(resp.body().bytes());
			} catch (Exception ex) {
				SpotifyMod.LOGGER.warn("Could not fetch image {}", url, ex);
			}
			byte[] result = png;
			Minecraft.getInstance().execute(() -> {
				try {
					CoverTextures.put(url, result);
				} finally {
					pendingImages.remove(url);
				}
			});
		});
	}

	public void pause() {
		submit(() -> {
			Player p = player;
			if (p != null) p.pause();
			return null;
		}, null);
	}

	public void resume() {
		submit(() -> {
			Player p = player;
			if (p != null) p.play();
			return null;
		}, null);
	}

	public void next() {
		submit(() -> {
			Player p = player;
			if (p != null) p.next();
			return null;
		}, null);
	}

	public void previous() {
		submit(() -> {
			Player p = player;
			if (p != null) p.previous();
			return null;
		}, null);
	}

	public void seek(long positionMs) {
		submit(() -> {
			Player p = player;
			if (p != null) p.seek((int) Math.max(0, positionMs));
			return null;
		}, null);
	}

	public void setShuffle(boolean on) {
		shuffle = on;
		submit(() -> {
			Player p = player;
			if (p != null) p.setShuffle(on);
			return null;
		}, null);
	}

	/**
	 * Whether shuffle is on. librespot has no getter, so this is what the player last set.
	 * shortcut: a shuffle toggled from another Spotify Connect client is not reflected here.
	 */
	public boolean isShuffle() {
		return shuffle;
	}

	public void setVolume(int percent) {
		submit(() -> {
			Player p = player;
			if (p != null) p.setVolume(Player.VOLUME_MAX * Math.max(0, Math.min(100, percent)) / 100);
			return null;
		}, null);
	}

	public void close() {
		submit(() -> {
			closeConnection();
			return null;
		}, null);
	}

	/** Always reset the state, even if a partially constructed player fails to close. */
	private void closeConnection() {
		Player oldPlayer = player;
		Session oldSession = session;
		player = null;
		session = null;
		displayName = null;
		clientTokenCache = null;
		shuffle = false;
		lyricsUri = "";
		lyrics.set(Lyrics.NONE);
		synchronized (playhead) { playhead.reset(); }
		endLoad();
		state.set(PlaybackState.EMPTY);
		try {
			if (oldPlayer != null) oldPlayer.close();
		} catch (Exception ex) {
			SpotifyMod.LOGGER.warn("Error closing Spotify player", ex);
		} finally {
			try {
				if (oldSession != null) oldSession.close();
			} catch (Exception ex) {
				SpotifyMod.LOGGER.warn("Error closing Spotify session", ex);
			}
		}
	}

	/** Runs a librespot task on the worker and reports success ({@code null}) or failure on the render thread. */
	private void submit(Callable<?> work, Consumer<Exception> onComplete) {
		worker.execute(() -> {
			Exception error = null;
			try {
				work.call();
			} catch (Exception ex) {
				error = ex;
			}
			if (error != null && onComplete == null)
				SpotifyMod.LOGGER.warn("Spotify operation failed", error);
			if (onComplete != null) {
				Exception result = error;
				Minecraft.getInstance().execute(() -> onComplete.accept(result));
			}
		});
	}

	private void loginStoredBlocking() throws Exception {
		if (session != null) return;

		File credentials = credentialsFile();
		if (!credentials.exists()) return; // nothing saved yet — the player must run /spotify login

		// Spotify's access point sometimes resets the very first connection; the next try goes
		// through. A transient failure must not be reported as a login problem, so retry once.
		for (int attempt = 1; ; attempt++) {
			try {
				session = newBuilder(credentials).stored(credentials).create();
				break;
			} catch (IOException ex) {
				if (attempt >= 2) throw ex;
				SpotifyMod.LOGGER.warn("Spotify auto-connect attempt {} failed ({}), retrying",
						attempt, ex.getMessage());
				Thread.sleep(1000);
			}
		}
		try {
			finishLogin();
		} catch (Exception ex) {
			closeConnection();
			throw ex;
		}
	}

	private void loginBlocking(Consumer<String> onAuthUrl) throws Exception {
		if (session != null) return;

		File credentials = credentialsFile();
		Session.Builder builder = newBuilder(credentials);

		if (credentials.exists()) {
			try {
				session = builder.stored(credentials).create();
			} catch (Exception ex) {
				// Stored login failed; offer fresh OAuth without deleting cached credentials.
				SpotifyMod.LOGGER.warn("Stored Spotify login failed, re-authenticating", ex);
				// Keep saved credentials until successful re-authorization replaces them.
			}
		}

		if (session == null) {
			// flow() calls getAuthUrl(), so overriding it captures the exact URL (and its PKCE
			// pair) that the flow will use, letting the UI show the full link.
			try (OAuth oauth = new OAuth(MercuryRequests.KEYMASTER_CLIENT_ID, OAUTH_REDIRECT) {
				@Override
				public String getAuthUrl() {
					String url = super.getAuthUrl();
					Minecraft.getInstance().execute(() -> onAuthUrl.accept(url));
					return url;
				}
			}) {
				builder.credentials(oauth.flow());
			}
			session = builder.create();
		}

		try {
			finishLogin();
		} catch (Exception ex) {
			closeConnection();
			throw ex;
		}
	}

	private File credentialsFile() {
		return new File(stateDir, "credentials.json");
	}

	private Session.Builder newBuilder(File credentials) {
		Session.Configuration conf = new Session.Configuration.Builder()
				.setStoreCredentials(true)
				.setStoredCredentialsFile(credentials)
				.setCacheEnabled(true)
				.setCacheDir(new File(stateDir, "cache"))
				.build();
		return new Session.Builder(conf).setDeviceName("Minecraft (Spotify Mod)");
	}

	/** Creates the player, subscribes to its events and resolves the friendly account name. */
	private void finishLogin() throws Exception {
		// Create the player first: its DeviceStateHandler registers the dealer listener that
		// receives the connection id, which the dealer may push as soon as the session is up.
		// Any slow work (resolving the display name hits the network) must come after that.
		PlayerConfiguration playerConf = new PlayerConfiguration.Builder()
				.setOutput(PlayerConfiguration.AudioOutput.MIXER)
				.setMixerSearchKeywords(new String[0]) // librespot NPEs if this is null; empty = default mixer
				.build();
		player = new Player(playerConf, session);
		player.addEventsListener(new PlaybackEvents());
		// Default to 20% so the mod doesn't blast at the account's previous volume.
		player.setVolume(Player.VOLUME_MAX * 20 / 100);
		state.set(PlaybackState.EMPTY.withVolume(20));

		displayName = resolveDisplayName();

		// The device is announced a moment after the session connects; until then the player
		// isn't ready and loading a context would throw. We don't block here (that delays the
		// login feedback); play() waits for readiness itself before loading.
		if (player.isReady()) SpotifyMod.LOGGER.info("Spotify session ready as {}", displayName);
		else SpotifyMod.LOGGER.info("Spotify session connected as {}, waiting for the device", displayName);
	}

	/**
	 * For OAuth logins Spotify reports the account id (not a readable name) as the session
	 * username. The Web API {@code /v1/me} rate-limits librespot's token (429), so use the
	 * internal user-profile endpoint (authenticated spclient) instead. Falls back to the id.
	 */
	private String resolveDisplayName() {
		try {
			JsonObject profile = session.api().getUserProfile(session.username(), null, null);
			if (profile.has("name") && !profile.get("name").isJsonNull()) {
				String name = profile.get("name").getAsString();
				if (!name.isBlank()) return name;
			}
		} catch (Exception ex) {
			SpotifyMod.LOGGER.warn("Could not fetch Spotify display name, using account id", ex);
		}
		return session.username();
	}

	/** Translates every librespot player event into a new {@link PlaybackState} snapshot. */
	private final class PlaybackEvents implements Player.EventsListener {
		@Override
		public void onContextChanged(Player player, String contextUri) {
			if (player != SpotifyService.this.player) return;
		}

		@Override
		public void onTrackChanged(Player player, PlayableId id, MetadataWrapper wrapper, boolean transitioning) {
			if (player != SpotifyService.this.player) return;
			// The track-changed event often arrives before its metadata (wrapper == null). Record the
			// URI from the id anyway so the UI stops showing "nothing playing"; onMetadataAvailable
			// then fills in title/artist/duration.
			if (wrapper != null) {
				String uri = id != null ? id.toSpotifyUri() : wrapper.id.toSpotifyUri();
				state.updateAndGet(s -> trackState(s, uri, wrapper).withPosition(0));
			} else if (id != null) {
				state.updateAndGet(s -> s.withUri(id.toSpotifyUri()));
			}
			// A new track restarts the clock, so the interpolated playhead must restart with it.
			anchorPlayhead(0);
		}

		@Override
		public void onMetadataAvailable(Player player, MetadataWrapper wrapper) {
			if (player != SpotifyService.this.player) return;
			if (wrapper == null) return;
			String uri = wrapper.id != null ? wrapper.id.toSpotifyUri() : state.get().uri();
			state.updateAndGet(s -> s.uri().isEmpty() || s.uri().equals(uri) ? trackState(s, uri, wrapper) : s);
		}

		@Override
		public void onPlaybackEnded(Player player) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withPlaying(false).withBuffering(false));
			anchorPlayhead(state.get().positionMs());
			endLoad();
		}

		@Override
		public void onPlaybackPaused(Player player, long position) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withPlaying(false).withPosition(position));
			anchorPlayhead(position);
		}

		@Override
		public void onPlaybackResumed(Player player, long position) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withPlaying(true).withPosition(position));
			anchorPlayhead(position);
		}

		@Override
		public void onPlaybackFailed(Player player, Exception ex) {
			if (player != SpotifyService.this.player) return;
			SpotifyMod.LOGGER.warn("Spotify playback failed", ex);
			state.updateAndGet(s -> s.withPlaying(false).withBuffering(false));
			anchorPlayhead(state.get().positionMs());
			endLoad();
		}

		@Override
		public void onTrackSeeked(Player player, long position) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withPosition(position));
			anchorPlayhead(position);
		}

		@Override
		public void onPlaybackHaltStateChanged(Player player, boolean halted, long position) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withBuffering(halted).withPosition(position));
			anchorPlayhead(position);
		}

		@Override
		public void onInactiveSession(Player player, boolean inactive) {
			if (player != SpotifyService.this.player) return;
		}

		@Override
		public void onVolumeChanged(Player player, float volume) {
			if (player != SpotifyService.this.player) return;
			// librespot already hands this over as a 0..1 fraction (value / VOLUME_MAX).
			state.updateAndGet(s -> s.withVolume(Math.round(volume * 100f)));
		}

		@Override
		public void onPanicState(Player player) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withPlaying(false).withBuffering(false));
			// A failed load panics the player without firing playbackFailed, so release the gate here too.
			endLoad();
		}

		@Override
		public void onStartedLoading(Player player) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withBuffering(true));
		}

		@Override
		public void onFinishedLoading(Player player) {
			if (player != SpotifyService.this.player) return;
			state.updateAndGet(s -> s.withBuffering(false));
			endLoad();
		}
	}

	private static PlaybackState trackState(PlaybackState s, String uri, MetadataWrapper wrapper) {
		return s.withTrack(uri, nz(wrapper.getName()), nz(wrapper.getArtist()), nz(wrapper.getAlbumName()),
				wrapper.duration(), coverId(wrapper));
	}

	/** Largest available cover image's file id as a stable cache key, or "" when there is none. */
	private static String coverId(MetadataWrapper wrapper) {
		return coverId(wrapper.getCoverImage());
	}

	/** The largest image in a cover group, as the file id Spotify's image CDN is addressed by. */
	static String coverId(Metadata.ImageGroup cover) {
		if (cover == null || cover.getImageCount() == 0) return "";
		Metadata.Image best = cover.getImage(0);
		for (Metadata.Image image : cover.getImageList())
			if (image.getWidth() > best.getWidth()) best = image;
		return best.hasFileId() ? hex(best.getFileId().toByteArray()) : "";
	}

	/** Spotify's public image CDN, the same template librespot uses to fetch covers. */
	private static final String IMAGE_URL = "https://i.scdn.co/image/";

	/** A cover group's public URL, or "" when the group carries no usable image. */
	static String coverUrl(Metadata.ImageGroup cover) {
		String id = coverId(cover);
		return id.isEmpty() ? "" : IMAGE_URL + id;
	}

	/** A playlist stores its cover as an image file id, the same key the image CDN is addressed by. */
	static String coverUrl(ByteString picture) {
		return picture.isEmpty() ? "" : IMAGE_URL + hex(picture.toByteArray());
	}

	/** Every artist on a track, joined as "A, B". */
	static String artists(Metadata.Track track) {
		StringBuilder names = new StringBuilder();
		for (Metadata.Artist artist : track.getArtistList()) {
			if (names.length() > 0) names.append(", ");
			names.append(artist.getName());
		}
		return names.toString();
	}

	static String hex(byte[] bytes) {
		StringBuilder sb = new StringBuilder(bytes.length * 2);
		for (byte b : bytes)
			sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
		return sb.toString();
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

	/** Accepts Spotify URIs and valid share links, including localized links. */
	public static String toUri(String input) {
		return SpotifyUri.parse(input);
	}

	private Player player() {
		if (player == null) throw new IllegalStateException("Not logged in. Run /spotify login first.");
		return player;
	}

	/**
	 * The device only becomes ready once Spotify pushes our connection id over the dealer; calling
	 * {@code load} before that makes librespot throw on its own queue thread. Wait briefly instead.
	 */
	private Player readyPlayer() throws Exception {
		Player p = player();
		for (int i = 0; i < 100 && !p.isReady(); i++) Thread.sleep(100);
		if (!p.isReady())
			throw new IllegalStateException("Spotify ainda não está pronto, tente novamente em alguns segundos.");
		return p;
	}

	/** True from the moment a context load starts until it finishes (or fails). */
	private boolean loadingContext;

	/**
	 * Blocks until the previous context load has finished. Two overlapping loads make librespot
	 * clear its track list while the first load's queue thread is still reading it, crashing with
	 * {@code IndexOutOfBoundsException} in {@code StateWrapper.getCurrentTrack}. Gives up after a
	 * while so a stuck load can't wedge playback forever.
	 */
	private synchronized void awaitIdleLoad() throws InterruptedException {
		long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(15);
		while (loadingContext) {
			long remaining = deadline - System.nanoTime();
			if (remaining <= 0) throw new IllegalStateException(
					"A reprodução anterior ainda está carregando. Tente novamente.");
			java.util.concurrent.TimeUnit.NANOSECONDS.timedWait(this, remaining);
		}
	}

	private synchronized void beginLoad() {
		loadingContext = true;
	}

	private synchronized void endLoad() {
		loadingContext = false;
		notifyAll();
	}
}
