package com.saymuc.spotifymod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.protobuf.ByteString;
import com.spotify.metadata.Metadata;
import com.spotify.playlist4.Playlist4ApiProto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SpotifyServiceTest {

    @Test void accessPointPingHasTenSecondGrace(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir){
        var service=new SpotifyService(dir.toFile());
        var credentials=dir.resolve("credentials.json").toFile();
        var config=service.sessionConfiguration(credentials);
        assertEquals(10,config.connectionTimeout);
        assertEquals(credentials,config.storedCredentialsFile);
        assertEquals(dir.resolve("cache").toFile(),config.cacheDir);
    }


	// --- toUri ---

	@Test
	void keepsNativeUris() {
		assertEquals("spotify:track:abc", SpotifyService.toUri("spotify:track:abc"));
		assertEquals("spotify:episode:x", SpotifyService.toUri("  spotify:episode:x  "));
	}

	@Test
	void stripsQueryAndLocaleFromShareLinks() {
		assertEquals("spotify:track:abc",
				SpotifyService.toUri("https://open.spotify.com/track/abc?si=123"));
		assertEquals("spotify:album:xyz",
				SpotifyService.toUri("https://open.spotify.com/intl-pt/album/xyz"));
	}

	@Test
	void takesTheFirstTypeSegmentOfAPath() {
		assertEquals("spotify:playlist:abc",
				SpotifyService.toUri("https://open.spotify.com/playlist/abc/def"));
	}

	@Test
	void recognisesEveryShareType() {
		for (String type : new String[]{"track", "album", "playlist", "artist", "episode", "show"})
			assertEquals("spotify:" + type + ":id",
					SpotifyService.toUri("https://open.spotify.com/" + type + "/id"));
	}

	@Test
	void rejectsAnythingElse() {
		assertThrows(IllegalArgumentException.class, () -> SpotifyService.toUri("hello"));
		assertThrows(IllegalArgumentException.class,
				() -> SpotifyService.toUri("https://open.spotify.com/unknown/id"));
		assertThrows(IllegalArgumentException.class, () -> SpotifyService.toUri(""));
	}

	// --- search result parsing ---

	@Test
	void imagePrefersTheSmallestSourceThatIsBigEnough() {
		JsonObject data = json("{\"coverArt\":{\"sources\":["
				+ "{\"url\":\"small\",\"width\":32},{\"url\":\"big\",\"width\":300},{\"url\":\"mid\",\"width\":64}]}}");
		assertEquals("mid", SpotifyBrowser.image(data));
	}

	@Test
	void imageFallsBackToTheFirstWhenAllAreSmall() {
		JsonObject data = json("{\"coverArt\":{\"sources\":[{\"url\":\"a\",\"width\":32},{\"url\":\"b\",\"width\":16}]}}");
		assertEquals("a", SpotifyBrowser.image(data));
	}

	@Test
	void imageFallsBackToTheFirstWhenWidthIsMissing() {
		assertEquals("only", SpotifyBrowser.image(json("{\"coverArt\":{\"sources\":[{\"url\":\"only\"}]}}")));
	}

	@Test
	void imageReadsEveryResultTypePath() {
		assertEquals("av", SpotifyBrowser.image(
				json("{\"visuals\":{\"avatarImage\":{\"sources\":[{\"url\":\"av\",\"width\":100}]}}}")));
		assertEquals("img", SpotifyBrowser.image(
				json("{\"images\":{\"items\":[{\"sources\":[{\"url\":\"img\",\"width\":100}]}]}}")));
	}

	@Test
	void imageIsEmptyWhenThereAreNoSources() {
		assertEquals("", SpotifyBrowser.image(json("{}")));
		assertEquals("", SpotifyBrowser.image(json("{\"coverArt\":{\"sources\":[]}}")));
	}

	@Test
	void subtitleJoinsTheArtists() {
		JsonObject data = json("{\"artists\":{\"items\":[{\"profile\":{\"name\":\"A\"}},{\"profile\":{\"name\":\"B\"}}]}}");
		assertEquals("A, B", SpotifyBrowser.subtitle(data, "Faixa"));
	}

	@Test
	void subtitleUsesThePlaylistOwner() {
		JsonObject data = json("{\"ownerV2\":{\"data\":{\"username\":\"bob\"}}}");
		assertEquals("bob", SpotifyBrowser.subtitle(data, "Playlist"));
	}

	@Test
	void subtitleFallsBackToTheLabel() {
		assertEquals("Álbum", SpotifyBrowser.subtitle(json("{}"), "Álbum"));
	}

	// --- metadata helpers ---

	@Test
	void artistsJoinsEveryName() {
		Metadata.Track track = Metadata.Track.newBuilder()
				.addArtist(Metadata.Artist.newBuilder().setName("A"))
				.addArtist(Metadata.Artist.newBuilder().setName("B"))
				.build();
		assertEquals("A, B", SpotifyService.artists(track));
	}

	@Test
	void artistsIsEmptyWithoutArtists() {
		assertEquals("", SpotifyService.artists(Metadata.Track.getDefaultInstance()));
	}

	@Test
	void coverIdPicksTheLargestImage() {
		Metadata.ImageGroup group = Metadata.ImageGroup.newBuilder()
				.addImage(Metadata.Image.newBuilder().setWidth(64).setFileId(ByteString.copyFrom(new byte[]{1})))
				.addImage(Metadata.Image.newBuilder().setWidth(640).setFileId(ByteString.copyFrom(new byte[]{2, 3})))
				.addImage(Metadata.Image.newBuilder().setWidth(300).setFileId(ByteString.copyFrom(new byte[]{4})))
				.build();
		assertEquals("0203", SpotifyService.coverId(group));
	}

	@Test
	void coverIdIsEmptyWithoutImagesOrFileIds() {
		assertEquals("", SpotifyService.coverId(Metadata.ImageGroup.getDefaultInstance()));

		Metadata.ImageGroup noFileId = Metadata.ImageGroup.newBuilder()
				.addImage(Metadata.Image.newBuilder().setWidth(640)).build();
		assertEquals("", SpotifyService.coverId(noFileId));
	}

	@Test
	void coverUrlBuildsTheCdnUrl() {
		Metadata.ImageGroup group = Metadata.ImageGroup.newBuilder()
				.addImage(Metadata.Image.newBuilder().setWidth(100).setFileId(ByteString.copyFrom(new byte[]{0x0f})))
				.build();
		assertEquals("https://i.scdn.co/image/0f", SpotifyService.coverUrl(group));
	}

	@Test
	void coverUrlOfAPlaylistPicture() {
		assertEquals("https://i.scdn.co/image/0a0b",
				SpotifyService.coverUrl(ByteString.copyFrom(new byte[]{0x0a, 0x0b})));
		assertEquals("", SpotifyService.coverUrl(ByteString.EMPTY));
	}

	@Test
	void hexFormatsBytesAsLowercasePairs() {
		assertEquals("000fff", SpotifyService.hex(new byte[]{0, 15, (byte) 0xff}));
		assertEquals("", SpotifyService.hex(new byte[0]));
	}

	@Test
	void firstTrackUriSkipsNonTracks() {
		Playlist4ApiProto.SelectedListContent list = Playlist4ApiProto.SelectedListContent.newBuilder()
				.setRevision(ByteString.copyFrom(new byte[]{1}))
				.setContents(Playlist4ApiProto.ListItems.newBuilder()
						.setPos(0).setTruncated(false)
						.addItems(Playlist4ApiProto.Item.newBuilder().setUri("spotify:episode:e"))
						.addItems(Playlist4ApiProto.Item.newBuilder().setUri("spotify:track:a"))
						.addItems(Playlist4ApiProto.Item.newBuilder().setUri("spotify:track:b")))
				.build();
		assertEquals("spotify:track:a", SpotifyBrowser.firstTrackUri(list));
	}

	@Test
	void firstTrackUriIsEmptyWithoutTracks() {
		Playlist4ApiProto.SelectedListContent list = Playlist4ApiProto.SelectedListContent.newBuilder()
				.setRevision(ByteString.copyFrom(new byte[]{1}))
				.setContents(Playlist4ApiProto.ListItems.newBuilder()
						.setPos(0).setTruncated(false)
						.addItems(Playlist4ApiProto.Item.newBuilder().setUri("spotify:episode:e")))
				.build();
		assertEquals("", SpotifyBrowser.firstTrackUri(list));
	}

	private static JsonObject json(String text) {
		return JsonParser.parseString(text).getAsJsonObject();
	}
}
