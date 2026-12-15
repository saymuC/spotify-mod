package com.saymuc.spotifymod.client;

import com.google.gson.JsonObject;
import com.saymuc.spotifymod.SpotifyMod;
import xyz.gianlu.librespot.core.OAuth;
import xyz.gianlu.librespot.core.Session;
import xyz.gianlu.librespot.mercury.MercuryRequests;
import xyz.gianlu.librespot.player.Player;
import xyz.gianlu.librespot.player.PlayerConfiguration;

import java.io.File;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Wraps librespot-java: logs in with the user's real Spotify account (Spotify Connect)
 * and plays audio through the local sound mixer.
 */
public final class SpotifyService {
	/** Must match the redirect URI librespot's own {@code oauth()} uses for this client ID. */
	private static final String OAUTH_REDIRECT = "http://127.0.0.1:5588/login";

	private final File stateDir;
	private Session session;
	private Player player;
	private String displayName;

	public SpotifyService(File stateDir) {
		this.stateDir = stateDir;
		// librespot writes credentials.json/cache here; the game won't create the folder for us.
		if (!stateDir.exists() && !stateDir.mkdirs())
			SpotifyMod.LOGGER.warn("Could not create Spotify state directory: {}", stateDir);
	}

	public synchronized boolean isConnected() {
		return player != null;
	}

	/** The account's display name, or {@code null} before a successful login. */
	public synchronized String displayName() {
		return displayName;
	}

	/** Connects using credentials from a previous login. Returns false when there is nothing to do. */
	public synchronized boolean loginStored() throws Exception {
		if (session != null) return false;

		File credentials = credentialsFile();
		if (!credentials.exists()) return false; // nothing saved yet — the player must run /spotify login

		session = newBuilder(credentials).stored(credentials).create();
		finishLogin();
		return true;
	}

	/**
	 * Logs in, reusing stored credentials if present. On a fresh login the caller's
	 * {@code onAuthUrl} is invoked with the authorization URL that the user must open, so the UI
	 * can show it (librespot only logs it to the console, which a shipped mod doesn't have).
	 */
	public synchronized void login(Consumer<String> onAuthUrl) throws Exception {
		if (session != null) return;

		File credentials = credentialsFile();
		Session.Builder builder = newBuilder(credentials);

		if (credentials.exists()) {
			try {
				session = builder.stored(credentials).create();
			} catch (Exception ex) {
				// Stored credentials are stale or revoked: drop them and do a fresh OAuth login.
				SpotifyMod.LOGGER.warn("Stored Spotify credentials are no longer valid, re-authenticating", ex);
				if (!credentials.delete())
					SpotifyMod.LOGGER.warn("Could not delete stale credentials file: {}", credentials);
			}
		}

		if (session == null) {
			// flow() calls getAuthUrl(), so overriding it captures the exact URL (and its PKCE
			// pair) that the flow will use, letting the UI show the full link.
			try (OAuth oauth = new OAuth(MercuryRequests.KEYMASTER_CLIENT_ID, OAUTH_REDIRECT) {
				@Override
				public String getAuthUrl() {
					String url = super.getAuthUrl();
					onAuthUrl.accept(url);
					return url;
				}
			}) {
				builder.credentials(oauth.flow());
			}
			session = builder.create();
		}

		finishLogin();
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

	/** Creates the player and resolves the friendly account name once the session exists. */
	private void finishLogin() throws Exception {
		displayName = resolveDisplayName();

		PlayerConfiguration playerConf = new PlayerConfiguration.Builder()
				.setOutput(PlayerConfiguration.AudioOutput.MIXER)
				.setMixerSearchKeywords(new String[0]) // librespot NPEs if this is null; empty = default mixer
				.build();
		player = new Player(playerConf, session);

		// The device is announced a moment after the session connects; loading a context before
		// that throws IllegalStateException. Wait so the user's first /spotify play works.
		for (int i = 0; i < 40 && !player.isReady(); i++) {
			try {
				Thread.sleep(250);
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				break;
			}
		}

		SpotifyMod.LOGGER.info("Spotify session ready as {}", displayName);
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

	public synchronized void play(String input) throws Exception {
		player().load(toUri(input), true, false);
	}

	private static final Set<String> SHARE_TYPES =
			Set.of("track", "album", "playlist", "artist", "episode", "show");

	/**
	 * Accepts a {@code spotify:...} URI or an {@code open.spotify.com/...} share link and
	 * returns the URI form. Throws if the input is neither.
	 * Share links carry a locale prefix (e.g. {@code /intl-pt/track/<id>}), so we scan for the
	 * type segment instead of assuming it is first.
	 * shortcut: no support for spotify.link short links (they need an HTTP redirect).
	 */
	public static String toUri(String input) {
		String s = input.trim();
		if (s.startsWith("spotify:")) return s;

		int idx = s.indexOf("open.spotify.com/");
		if (idx != -1) {
			String path = s.substring(idx + "open.spotify.com/".length());
			int query = path.indexOf('?');
			if (query != -1) path = path.substring(0, query);
			String[] parts = path.split("/");
			for (int i = 0; i + 1 < parts.length; i++) {
				if (SHARE_TYPES.contains(parts[i]) && !parts[i + 1].isBlank())
					return "spotify:" + parts[i] + ":" + parts[i + 1];
			}
		}

		throw new IllegalArgumentException("Not a Spotify URI or link: " + input);
	}

	public synchronized void pause() {
		if (player != null) player.pause();
	}

	public synchronized void resume() {
		if (player != null) player.play();
	}

	public synchronized void next() {
		if (player != null) player.next();
	}

	public synchronized void previous() {
		if (player != null) player.previous();
	}

	public synchronized void setVolume(int percent) {
		if (player != null) player.setVolume(Player.VOLUME_MAX * Math.max(0, Math.min(100, percent)) / 100);
	}

	public synchronized void close() {
		if (player != null) {
			player.close();
			player = null;
		}
		if (session != null) {
			try {
				session.close();
			} catch (java.io.IOException ex) {
				SpotifyMod.LOGGER.warn("Error closing Spotify session", ex);
			}
			session = null;
		}
	}

	private Player player() {
		if (player == null) throw new IllegalStateException("Not logged in. Run /spotify login first.");
		return player;
	}
}
