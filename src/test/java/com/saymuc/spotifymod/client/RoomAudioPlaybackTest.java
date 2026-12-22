package com.saymuc.spotifymod.client;
import org.junit.jupiter.api.Test;
class RoomAudioPlaybackTest {
    @Test void controls()throws Exception{RoomAudioPlaybackChecks.controls();}
    @Test void failures()throws Exception{RoomAudioPlaybackChecks.failures();}
    @Test void cancellation()throws Exception{RoomAudioPlaybackChecks.cancellation();}
}
