package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaybackStateTest {

	@Test
	void emptyHasNoTrackAndIsStopped() {
		assertEquals("", PlaybackState.EMPTY.uri());
		assertEquals("", PlaybackState.EMPTY.title());
		assertEquals(0, PlaybackState.EMPTY.durationMs());
		assertFalse(PlaybackState.EMPTY.playing());
		assertEquals(0, PlaybackState.EMPTY.volume());
		assertFalse(PlaybackState.EMPTY.buffering());
	}

	@Test
	void withTrackSetsTheTrackFields() {
		PlaybackState state = PlaybackState.EMPTY.withTrack("u", "t", "a", "al", 1234, "cover");
		assertEquals("u", state.uri());
		assertEquals("t", state.title());
		assertEquals("a", state.artist());
		assertEquals("al", state.album());
		assertEquals(1234, state.durationMs());
		assertEquals("cover", state.coverId());
	}

	@Test
	void withUriClearsTheTrackButKeepsTheTransport() {
		PlaybackState playing = PlaybackState.EMPTY
				.withTrack("old", "t", "a", "al", 1234, "cover")
				.withPlaying(true)
				.withVolume(50)
				.withBuffering(true);

		PlaybackState next = playing.withUri("new");
		assertEquals("new", next.uri());
		assertEquals("", next.title());
		assertEquals("", next.artist());
		assertEquals("", next.album());
		assertEquals(0, next.durationMs());
		assertEquals(0, next.positionMs());
		assertEquals("", next.coverId());
		// The user's playback settings survive a track change.
		assertTrue(next.playing());
		assertEquals(50, next.volume());
		assertTrue(next.buffering());
	}

	@Test
	void eachWitherChangesOnlyItsOwnField() {
		PlaybackState base = PlaybackState.EMPTY.withTrack("u", "t", "a", "al", 1000, "c");

		assertEquals(500, base.withPosition(500).positionMs());
		assertEquals("t", base.withPosition(500).title());
		assertTrue(base.withPlaying(true).playing());
		assertEquals("t", base.withPlaying(true).title());
		assertEquals(70, base.withVolume(70).volume());
		assertEquals("u", base.withVolume(70).uri());
		assertTrue(base.withBuffering(true).buffering());
		assertEquals(1000, base.withBuffering(true).durationMs());
	}
}
