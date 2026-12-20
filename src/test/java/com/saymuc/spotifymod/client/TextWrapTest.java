package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextWrapTest {

	/** One column per character, so the widths in the tests are easy to read. */
	private static List<String> wrap(String text, int maxWidth) {
		return TextWrap.wrap(text, maxWidth, String::length);
	}

	@Test
	void breaksBetweenWords() {
		assertEquals(List.of("aa bb", "cc"), wrap("aa bb cc", 5));
	}

	@Test
	void keepsALineThatFitsExactly() {
		assertEquals(List.of("aa bb"), wrap("aa bb", 5));
		assertEquals(List.of("hello"), wrap("hello", 10));
	}

	@Test
	void collapsesRunOfSpaces() {
		assertEquals(List.of("a b"), wrap("a  b", 5));
	}

	@Test
	void aWordWiderThanTheRowIsChopped() {
		assertEquals(List.of("abc", "def"), wrap("abcdef", 3));
	}

	@Test
	void choppedLongWordIsFollowedByTheNextWord() {
		assertEquals(List.of("abc", "def", "gh"), wrap("abcdef gh", 3));
	}

	@Test
	void blankInputYieldsNothing() {
		assertTrue(wrap(null, 10).isEmpty());
		assertTrue(wrap("", 10).isEmpty());
		assertTrue(wrap("   ", 10).isEmpty());
		assertTrue(wrap("abc", 0).isEmpty());
	}

	@Test
	void everyRowFitsTheWidth() {
		List<String> rows = wrap("the quick brown fox jumps over the lazy dog", 10);
		assertTrue(rows.size() > 1);
		for (String row : rows) assertTrue(row.length() <= 10, row);
	}

	@Test
	void everyRowFitsTheWidthEvenWithOverLongWords() {
		List<String> rows = wrap("a verylongwordindeed b", 5);
		for (String row : rows) assertTrue(row.length() <= 5, row);
	}
}
