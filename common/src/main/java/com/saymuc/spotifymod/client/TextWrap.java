package com.saymuc.spotifymod.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Breaks a phrase into rows that fit a width, so a long lyric can be shown in several rows instead
 * of having its end cut off.
 *
 * <p>Pure: the width measurement is passed in, so this can be checked without a game window.
 */
public final class TextWrap {
	private TextWrap() {
	}

	/**
	 * Greedy word wrap: each row takes as many whole words as fit, so a word is never split in the
	 * middle unless that single word alone is wider than the whole row (there is nothing else to do
	 * with it then).
	 *
	 * @param width the drawn width of a string
	 */
	public static List<String> wrap(String text, int maxWidth, ToIntFunction<String> width) {
		List<String> rows = new ArrayList<>();
		text=DisplayText.clean(text);
		if (text.isBlank() || maxWidth <= 0) return rows;
		StringBuilder row = new StringBuilder();
		for (String word : text.strip().split("\\s+")) {
			if (word.isEmpty()) continue;
			if (row.length() == 0) row.append(word);
			else if (width.applyAsInt(row + " " + word) <= maxWidth) row.append(' ').append(word);
			else {
				rows.add(row.toString());
				row.setLength(0);
				row.append(word);
			}
			// Only reached by a word wider than a whole row: chop it so it can't run past the column.
			while (width.applyAsInt(row.toString()) > maxWidth) {
				int fit = Character.charCount(row.codePointAt(0));
				while (fit < row.length()) {
					int next = fit + Character.charCount(row.codePointAt(fit));
					if (width.applyAsInt(row.substring(0, next)) > maxWidth) break;
					fit = next;
				}
				rows.add(row.substring(0, fit));
				row.delete(0, fit);
			}
		}
		if (row.length() > 0) rows.add(row.toString());
		return rows;
	}
}
