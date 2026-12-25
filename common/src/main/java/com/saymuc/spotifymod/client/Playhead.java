package com.saymuc.spotifymod.client;

/**
 * The playback position shown in the UI.
 *
 * <p>librespot only moves its clock when it decodes an audio buffer, so the value it reports arrives
 * in bursts: feeding that straight to the screen makes the lyrics and the progress bar step. This
 * advances at real time between reads and eases toward the last reported value, so the display
 * slides continuously and still ends up where the audio actually is. A jump bigger than a second and
 * a half (a seek, a new track) is followed exactly instead of being eased over.
 */
public final class Playhead {
	/** Anything further apart than this can't be the same continuous playback. */
	private static final long SNAP_MS = 1500;
	/** Most the display may be pulled toward the reported value in one update, to keep it smooth. */
	private static final long MAX_CORRECTION_MS = 8;
	/** How far the display may run ahead of the audio before it holds instead of advancing. */
	private static final long MAX_LEAD_MS = 350;

	private long value = -1;
	private long updatedAt;
	private long reported;
	private boolean advancing;

	/**
	 * @param reportedMs the position librespot reports
	 * @param advancing  whether the audio is actually moving forward
	 * @param nowNanos   the local clock
	 * @return the position to show
	 */
	public long update(long reportedMs, boolean advancing, long nowNanos) {
        long elapsed = value < 0 || !this.advancing ? 0 : Math.max(0, (nowNanos - updatedAt) / 1_000_000L);
        this.reported = Math.max(0, reportedMs);
        if (value < 0 || !advancing || Math.abs(this.reported - value) > SNAP_MS) {
            value = this.reported;
        } else {
            long next = Math.min(value + elapsed, this.reported + MAX_LEAD_MS);
            value = clamp(next + clamp(this.reported - next,
                    -MAX_CORRECTION_MS, MAX_CORRECTION_MS), 0, this.reported + MAX_LEAD_MS);
        }
        this.advancing = advancing;
		updatedAt = nowNanos;
		return Math.max(0, value);
	}

	/**
	 * The position to show at {@code nowNanos}, without moving the clock on. The screen animates on
	 * every frame, but the position is only refreshed once per client tick, so between ticks this
	 * fills in the time that has passed: sampling it each frame is what keeps the lyrics and the
	 * progress bar gliding instead of stepping 20 times a second.
	 */
	public long sample(long nowNanos) {
		if (value < 0 || !advancing) return Math.max(0, value);
		long elapsed = Math.max(0, (nowNanos - updatedAt) / 1_000_000L);
		return Math.min(value + elapsed, reported + MAX_LEAD_MS);
	}

	/** Jumps straight to a position without easing (pause, seek, new track). */
	public void anchor(long positionMs, long nowNanos) {
		value = Math.max(0, positionMs);
		reported = value;
		advancing = false;
		updatedAt = nowNanos;
	}

    private static long clamp(long value,long min,long max){return Math.max(min,Math.min(max,value));}

	public void reset() {
		value = -1;
		advancing = false;
	}
}
