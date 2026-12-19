package com.saymuc.spotifymod.client;

/**
 * Immutable snapshot of the current Spotify playback. {@link SpotifyService} publishes it and the
 * UI/HUD only reads it, so it is always safe to read from the render thread.
 */
public record PlaybackState(
		String uri,
		String title,
		String artist,
		String album,
		long durationMs,
		long positionMs,
		boolean playing,
		int volume,
		boolean buffering,
		String coverId) {

	/** Nothing loaded yet. */
	public static final PlaybackState EMPTY =
			new PlaybackState("", "", "", "", 0L, 0L, false, 0, false, "");

	public PlaybackState withTrack(String uri, String title, String artist, String album,
								   long durationMs, String coverId) {
		return new PlaybackState(uri, title, artist, album, durationMs, positionMs, playing, volume, buffering, coverId);
	}

	/** Swaps only the URI and clears the per-track fields — used when a track change arrives before its metadata. */
	public PlaybackState withUri(String uri) {
		return new PlaybackState(uri, "", "", "", 0L, 0L, playing, volume, buffering, "");
	}

	public PlaybackState withPosition(long positionMs) {
		return new PlaybackState(uri, title, artist, album, durationMs, positionMs, playing, volume, buffering, coverId);
	}

	public PlaybackState withPlaying(boolean playing) {
		return new PlaybackState(uri, title, artist, album, durationMs, positionMs, playing, volume, buffering, coverId);
	}

	public PlaybackState withVolume(int volume) {
		return new PlaybackState(uri, title, artist, album, durationMs, positionMs, playing, volume, buffering, coverId);
	}

	public PlaybackState withBuffering(boolean buffering) {
		return new PlaybackState(uri, title, artist, album, durationMs, positionMs, playing, volume, buffering, coverId);
	}
}
