package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.SpotifyMod;
import xyz.gianlu.librespot.core.Session;
import xyz.gianlu.librespot.player.Player;
import xyz.gianlu.librespot.player.PlayerConfiguration;

import java.io.File;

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

		SpotifyMod.LOGGER.info("Spotify session ready as {}", session.username());
	}

	public synchronized void play(String uri) throws Exception {
		player().load(uri, true, false);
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
