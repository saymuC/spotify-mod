package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LyricsTest {

	@Test
	void parsesTimestampsAndDropsTags() {
		List<Lyrics.Line> lines = Lyrics.parse("[ar:Artist]\n[00:12.50]Hello\n[01:05.5]World\n\n");

		assertEquals(2, lines.size());
		assertEquals(new Lyrics.Line(12500, "Hello"), lines.get(0));
		assertEquals(new Lyrics.Line(65500, "World"), lines.get(1));
	}

	@Test
	void oneLineCanCarrySeveralTimestamps() {
		List<Lyrics.Line> lines = Lyrics.parse("[00:12.50][00:20.00]Repeat");

		assertEquals(2, lines.size());
		assertEquals(12500, lines.get(0).timeMs());
		assertEquals(20000, lines.get(1).timeMs());
	}

	@Test
	void fractionDigitsAreScaled() {
		assertEquals(500, Lyrics.parse("[00:00.5]x").get(0).timeMs());
		assertEquals(50, Lyrics.parse("[00:00.05]x").get(0).timeMs());
		assertEquals(500, Lyrics.parse("[00:00.500]x").get(0).timeMs());
		assertEquals(0, Lyrics.parse("[00:00]x").get(0).timeMs());
	}

	@Test
	void linesComeOutSorted() {
		List<Lyrics.Line> lines = Lyrics.parse("[00:30]b\n[00:10]a");
		assertEquals(10000, lines.get(0).timeMs());
		assertEquals(30000, lines.get(1).timeMs());
	}

	@Test
	void handlesCrlfLineEndings() {
		List<Lyrics.Line> lines = Lyrics.parse("[00:01]a\r\n[00:02]b");
		assertEquals(2, lines.size());
		assertEquals("a", lines.get(0).text());
	}

	@Test
	void emptyInputYieldsNothing() {
		assertTrue(Lyrics.parse(null).isEmpty());
		assertTrue(Lyrics.parse("").isEmpty());
		assertTrue(Lyrics.parse("[ar:Artist]\n[offset:250]").isEmpty()); // tags only
		assertTrue(Lyrics.parse("[00:10]").isEmpty()); // a timestamp with no text
	}

	@Test
	void indexAtFindsTheCurrentLine() {
		Lyrics lyrics = lyricsAt(0, 1000, 2000);
		assertEquals(-1, lyrics.indexAt(-1));
		assertEquals(0, lyrics.indexAt(0));
		assertEquals(0, lyrics.indexAt(999));
		assertEquals(1, lyrics.indexAt(1000));
		assertEquals(2, lyrics.indexAt(5000));
	}

	@Test
	void indexAtOnEmptyLyricsIsMinusOne() {
		Lyrics none = new Lyrics("u", false, List.of());
		assertEquals(-1, none.indexAt(1000));
		assertEquals(0.0, none.cursorAt(1000), 1e-9);
	}

	@Test
	void cursorRisesFromOneLineToTheNext() {
		Lyrics lyrics = lyricsAt(0, 10000);
		// The rise takes 320ms and starts 320ms before the next line.
		assertEquals(0.0, lyrics.cursorAt(0), 1e-9);
		assertEquals(0.0, lyrics.cursorAt(9680), 1e-9);
		assertEquals(0.15625, lyrics.cursorAt(9760), 1e-9);
		assertEquals(0.5, lyrics.cursorAt(9840), 1e-9);
		assertEquals(1.0, lyrics.cursorAt(10000), 1e-9);
	}

	@Test
	void cursorIsMinusOneBeforeTheFirstLine() {
		assertEquals(-1.0, lyricsAt(1000, 2000).cursorAt(0), 1e-9);
	}

	@Test
	void lastLineStaysPut() {
		assertEquals(1.0, lyricsAt(0, 10000).cursorAt(999999), 1e-9);
	}

	private static Lyrics lyricsAt(long... times) {
		List<Lyrics.Line> lines = new ArrayList<>();
		for (long time : times) lines.add(new Lyrics.Line(time, "line"));
		return new Lyrics("spotify:track:test", false, lines);
	}
}
