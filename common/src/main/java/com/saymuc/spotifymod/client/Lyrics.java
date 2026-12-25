package com.saymuc.spotifymod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Synced lyrics for one track, plus the lookup that provides them.
 *
 * <p>Lyrics come from <a href="https://lrclib.net">LRCLIB</a>, a free open-source database with a
 * public API and no key. It is queried in LRC format ("[01:23.45] text"), which is what lets us
 * scroll the lines in time with the song.
 *
 * <p>Everything in this class is plain Java (no Minecraft), so the lookup and the parser can be
 * exercised outside the game.
 */
public record Lyrics(String uri, boolean searching, List<Line> lines, boolean failed) {
	public Lyrics(String uri, boolean searching, List<Line> lines) {
		this(uri, searching, lines, false);
	}

	/** One line of the song. */
	public record Line(long timeMs, String text) {
        public Line { text=DisplayText.clean(text); }
	}

	/** Nothing loaded yet. */
	public static final Lyrics NONE = new Lyrics("", false, List.of());

	private static final String LRCLIB = "https://lrclib.net/api";
	private static final OkHttpClient HTTP = new OkHttpClient.Builder().callTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build();
	/** LRCLIB asks callers to identify themselves. */
	private static final String USER_AGENT = "minecraft-spotify-mod/0.1";
	/** How long the rise from one line to the next takes. Short, like Spotify's slide. */
	private static final int RISE_MS = 320;
	/** "[mm:ss]", "[mm:ss.xx]" and "[mm:ss.xxx]" all appear in the wild. */
	private static final Pattern TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");

	/** Marks this track as being looked up, so the UI can tell "loading" from "no lyrics". */
	public Lyrics withUri(String uri) {
		return new Lyrics(uri, true, List.of());
	}

	/** The index of the line being sung at {@code positionMs}, or {@code -1} before the first one. */
	public int indexAt(long positionMs) {
		// Upper bound: duplicate timestamps select the last line, as the original linear scan did.
		int low = 0, high = lines.size();
		while (low < high) {
			int mid = low + (high - low) / 2;
			if (lines.get(mid).timeMs() <= positionMs) low = mid + 1;
			else high = mid;
		}
		return low - 1;
	}

	/**
	 * Fractional line position: {@code 2.5} means halfway between line 2 and line 3.
	 *
	 * <p>The line being sung stays put while it is sung and only slides up in the moment before the
	 * next one arrives, which is how Spotify's lyrics move: hold, then a quick rise. A continuous
	 * drift reads as a slow crawl instead. The rise is a smooth step so it starts and ends softly,
	 * and it takes at most {@link #RISE_MS} however long the line is.
	 */
	public double cursorAt(long positionMs) {
		if (lines.isEmpty()) return 0;
		int current = indexAt(positionMs);
		// The last line has nothing to rise to, so it just stays up.
		if (current + 1 >= lines.size()) return current;
		long next = lines.get(current + 1).timeMs();
		long start = current < 0 ? 0 : lines.get(current).timeMs();
		long rise = Math.min(RISE_MS, (next - start) / 2);
		long since = positionMs - (next - rise);
		if (rise <= 0 || since < 0) return current;
		double t = Math.min(1.0, (double) since / rise);
		return current + t * t * (3 - 2 * t);
	}

	/**
	 * Parses LRC text. Several timestamps per line are allowed, and tag lines with no timestamp
	 * ({@code [ar:...]}, {@code [offset:...]}) are dropped.
	 */
	public static List<Line> parse(String lrc) {
		List<Line> out = new ArrayList<>();
		if (lrc == null) return out;
		for (String raw : lrc.split("\r?\n")) {
			Matcher matcher = TIME.matcher(raw);
			List<Long> times = new ArrayList<>();
			int end = -1;
			while (matcher.find()) {
				times.add(time(matcher));
				end = matcher.end();
			}
			if (times.isEmpty()) continue;
			String text = DisplayText.clean(raw.substring(end));
			if (text.isEmpty()) continue;
			for (long time : times) out.add(new Line(time, text));
		}
		out.sort(Comparator.comparingLong(Line::timeMs));
		return out;
	}

	/**
	 * Looks a track up on LRCLIB. Tries the exact endpoint first and falls back to a search, since
	 * the exact one rejects multi-artist names ("A, B") and durations that are off by more than 2s.
	 * Returns an empty result for a miss and a failed result for an unavailable service; never throws.
	 */
	public static Lyrics fetch(String uri, String artist, String track, long durationMs) {
		return fetch(uri, artist, track, durationMs, HTTP);
	}

	static Lyrics fetch(String uri, String artist, String track, long durationMs, OkHttpClient client) {
		try {
			JsonObject hit = get(client, artist, track, durationMs / 1000);
			if (hit == null || !hasSynced(hit)) hit = search(client, artist, track, durationMs);
			if (hit == null) return new Lyrics(uri, false, List.of());
			return new Lyrics(uri, false, parse(hit.get("syncedLyrics").getAsString()));
		} catch (Exception ex) {
			CoreLog.LOGGER.warn("Could not look up lyrics for {}", uri, ex);
			return new Lyrics(uri, false, List.of(), true);
		}
	}

	private static JsonObject get(OkHttpClient client, String artist, String track, long durationSeconds) throws IOException {
		String url = LRCLIB + "/get?artist_name=" + encode(artist) + "&track_name=" + encode(track)
				+ "&duration=" + durationSeconds;
		JsonElement body = getJson(client, url);
		if (body == null) return null;
		if (!body.isJsonObject()) throw new IOException("Unexpected LRCLIB response");
		JsonObject hit = body.getAsJsonObject();
		return hasSynced(hit) ? hit : null;
	}

	/** Picks the synced candidate whose duration is closest to ours, so live and studio cuts don't mix. */
	private static JsonObject search(OkHttpClient client, String artist, String track, long durationMs) throws IOException {
		JsonElement response = getJson(client, LRCLIB + "/search?track_name=" + encode(track) + "&artist_name=" + encode(artist));
		if (response == null) return null;
		if (!response.isJsonArray()) throw new IOException("Unexpected LRCLIB search response");
		return bestMatch(response.getAsJsonArray(), durationMs);
	}

	/** Reject unrelated versions; malformed rows must not hide a valid match. */
	static JsonObject bestMatch(JsonArray hits, long durationMs) {
		JsonObject best = null;
		long bestDelta = Long.MAX_VALUE;
		for (JsonElement element : hits) {
			if (!element.isJsonObject()) continue;
			JsonObject hit = element.getAsJsonObject();
			if (!hasSynced(hit)) continue;
			JsonElement duration = hit.get("duration");
			if (duration == null || !duration.isJsonPrimitive() || !duration.getAsJsonPrimitive().isNumber()) continue;
			double seconds = duration.getAsDouble();
			if (!Double.isFinite(seconds) || seconds <= 0 || durationMs <= 0) continue;
			double difference = Math.abs(seconds * 1000 - durationMs);
			if (difference > 5000) continue;
			long delta = Math.round(difference);
			if (delta < bestDelta) {
				bestDelta = delta;
				best = hit;
			}
		}
		return best;
	}

	private static boolean hasSynced(JsonObject body) {
		JsonElement synced = body.get("syncedLyrics");
		return synced != null && synced.isJsonPrimitive() && synced.getAsJsonPrimitive().isString()
				&& !synced.getAsString().isBlank();
	}

	/** The parsed body, or {@code null} for a confirmed HTTP 404 miss. */
	private static JsonElement getJson(OkHttpClient client, String url) throws IOException {
		Request request = new Request.Builder().url(url).header("User-Agent", USER_AGENT).build();
		try (Response response = client.newCall(request).execute()) {
			ResponseBody body = response.body();
			if (response.code() == 404) return null;
			if (response.code() != 200 || body == null) throw new IOException("LRCLIB HTTP " + response.code());
			byte[] raw=body.byteStream().readNBytes(512*1024+1);
            if(raw.length>512*1024)throw new IOException("LRCLIB response too large");
            return JsonParser.parseString(new String(raw,StandardCharsets.UTF_8));
		}
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

	private static long time(Matcher matcher) {
		long minutes = Long.parseLong(matcher.group(1));
		long seconds = Long.parseLong(matcher.group(2));
		String fraction = matcher.group(3);
		long millis = 0;
		if (fraction != null) {
			millis = Long.parseLong(fraction);
			// "5" is half a second, "50" is half a tenth, "500" is 500ms.
			millis *= switch (fraction.length()) {
				case 1 -> 100;
				case 2 -> 10;
				default -> 1;
			};
		}
		return minutes * 60000 + seconds * 1000 + millis;
	}
}
