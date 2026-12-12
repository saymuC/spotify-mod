package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.SpotifyMod;
import xyz.gianlu.librespot.core.Session;
import xyz.gianlu.librespot.player.Player;
import xyz.gianlu.librespot.player.PlayerConfiguration;

import java.io.File;
import java.util.Set;

/**
 * Wraps librespot-java: logs in with the user's real Spotify account (Spotify Connect)
 * and plays audio through the local sound mixer.
 */
public final class SpotifyService {
	private final File stateDir;
	private Session session;
	private Player player;

	public SpotifyService(File stateDir) {
		this.stateDir = stateDir;
		// librespot writes credentials.json/cache here; the game won't create the folder for us.
		if (!stateDir.exists() && !stateDir.mkdirs())
			SpotifyMod.LOGGER.warn("Could not create Spotify state directory: {}", stateDir);
	}

	public synchronized boolean isConnected() {
		return player != null;
	}

	/**
	 * Logs in. On the first run this opens the browser and blocks until the flow finishes,
	 * so call it from a background thread. Later runs reuse the stored credentials.
	 */
	public synchronized void login() throws Exception {
		if (session != null) return;

		File credentials = new File(stateDir, "credentials.json");
		Session.Configuration sessionConf = new Session.Configuration.Builder()
				.setStoreCredentials(true)
				.setStoredCredentialsFile(credentials)
				.setCacheEnabled(true)
				.setCacheDir(new File(stateDir, "cache"))
				.build();

		session = new Session.Builder(sessionConf)
				.setDeviceName("Minecraft (Spotify Mod)")
				.oauth()
				.create();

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

		SpotifyMod.LOGGER.info("Spotify session ready as {}", session.username());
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
