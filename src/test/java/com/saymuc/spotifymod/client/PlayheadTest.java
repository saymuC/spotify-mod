package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayheadTest {

	private static final long MS = 1_000_000L; // nanos per millisecond

	@Test
	void firstUpdateSnapsToTheReportedValue() {
		Playhead playhead = new Playhead();
		assertEquals(5000, playhead.update(5000, true, 0));
	}

	@Test
	void advancesAtRealTimeAndEasesTowardTheReportedValue() {
		Playhead playhead = new Playhead();
		playhead.update(5000, true, 0);
		// One second later the display has run ahead, then been pulled back a little at a time.
		assertEquals(5992, playhead.update(5000, true, 1000 * MS));
	}

	@Test
	void aBigJumpIsFollowedExactly() {
		Playhead playhead = new Playhead();
		playhead.update(5000, true, 0);
		assertEquals(20000, playhead.update(20000, true, MS));
	}

	@Test
	void aSmallReportedValueIsEasedNotSnapped() {
		Playhead playhead = new Playhead();
		playhead.update(5000, true, 0);
		// 1499ms away is inside the snap window, so the display is only nudged (advance 1ms, then
		// the correction is capped at MAX_CORRECTION_MS).
		assertEquals(5009, playhead.update(6499, true, MS));
	}

	@Test
	void neverGoesBelowZero() {
		Playhead playhead = new Playhead();
		assertEquals(0, playhead.update(-5000, false, 0));

		Playhead backwards = new Playhead();
		backwards.update(5, true, 0);
		assertEquals(0, backwards.update(0, true, MS));
	}

	@Test
	void sampleFillsInTheTimeBetweenTicksWhileAdvancing() {
		Playhead playhead = new Playhead();
		playhead.update(1000, true, 0);
		assertEquals(1350, playhead.sample(500 * MS)); // capped at MAX_LEAD_MS (350ms)
	}

	@Test
	void sampleHoldsStillWhenNotAdvancing() {
		Playhead playhead = new Playhead();
		playhead.update(1000, false, 0);
		assertEquals(1000, playhead.sample(5000 * MS));
	}

	@Test
	void anchoredPositionDoesNotAdvanceUntilPlaying() {
		Playhead playhead = new Playhead();
		playhead.anchor(2000, 0);
		assertEquals(2000, playhead.sample(1000 * MS));
	}

	@Test
	void resetSnapsAgain() {
		Playhead playhead = new Playhead();
		playhead.update(5000, true, 0);
		playhead.reset();
		assertEquals(700, playhead.update(700, true, MS));
	}
}
