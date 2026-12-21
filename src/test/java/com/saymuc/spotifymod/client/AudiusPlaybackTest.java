package com.saymuc.spotifymod.client;
import org.junit.jupiter.api.Test;
class AudiusPlaybackTest {
    @Test void controls()throws Exception{AudiusPlaybackChecks.controls();}
    @Test void failures()throws Exception{AudiusPlaybackChecks.failures();}
    @Test void latestWins()throws Exception{AudiusPlaybackChecks.latestWins();}
}
