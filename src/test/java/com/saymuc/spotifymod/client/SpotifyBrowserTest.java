package com.saymuc.spotifymod.client;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpotifyBrowserTest {
    private static LookupResult<SearchItem> parse(String json) {
        return SpotifyBrowser.parseSearchResponse(JsonParser.parseString(json).getAsJsonObject(),
                "tracksV2", true, "Faixa");
    }

    @Test void successfulEmptyResultIsNotAnError() {
        var result = parse("""
                {"data":{"searchV2":{"tracksV2":{"items":[]}}}}
                """);
        assertEquals(LookupResult.Status.SUCCESS, result.status());
        assertEquals(List.of(), result.items());
    }

    @Test void graphqlErrorWithoutDataIsFailure() {
        var result = parse("""
                {"errors":[{"message":"unavailable"}]}
                """);
        assertEquals(LookupResult.Status.FAILED, result.status());
    }

    @Test void malformedResponseIsFailureNotEmpty() {
        assertEquals(LookupResult.Status.FAILED, parse("""
                {"data":{"searchV2":{"tracksV2":{"items":null}}}}
                """).status());
    }

    @Test void validTrackIsMappedAndMalformedRowsAreSkipped() {
        var result = parse("""
                {"data":{"searchV2":{"tracksV2":{"items":[
                {"item":{"data":{"uri":"spotify:track:a","name":"Song",
                "artists":{"items":[{"profile":{"name":"Artist"}}]},
                "coverArt":{"sources":[{"url":"https://i.scdn.co/image/cover","width":64}]}}}},
                {"item":{"data":{"name":"Missing URI"}}}, null
                ]}}}}
                """);
        assertEquals(LookupResult.Status.SUCCESS, result.status());
        assertEquals(List.of(new SearchItem("spotify:track:a","Song","Artist",
                "https://i.scdn.co/image/cover")), result.items());
    }

    @Test void graphqlPartialDataIsKept() {
        var result = parse("""
                {"data":{"searchV2":{"tracksV2":{"items":[
                {"item":{"data":{"uri":"spotify:track:a","name":"Song"}}}
                ]}}},"errors":[{"message":"partial response"}]}
                """);
        assertEquals(LookupResult.Status.PARTIAL, result.status());
        assertEquals(List.of(new SearchItem("spotify:track:a","Song","Faixa","")), result.items());
    }
}
