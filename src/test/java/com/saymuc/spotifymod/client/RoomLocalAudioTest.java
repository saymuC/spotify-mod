package com.saymuc.spotifymod.client;
import org.junit.jupiter.api.Test;
class RoomLocalAudioTest {
    @Test void capture(){RoomLocalAudioChecks.capture();}
    @Test void local()throws Exception{RoomLocalAudioChecks.local();}
}
