package com.saymuc.spotifymod.party;
import org.junit.jupiter.api.Test;
class RoomBehaviorTest {
    @Test void acknowledgmentsAndFanout(){RoomBehaviorChecks.acknowledgmentsAndFanout();}
    @Test void lifecycle(){RoomBehaviorChecks.lifecycle();}
    @Test void permissions(){RoomBehaviorChecks.permissions();}
    @Test void synchronization(){RoomBehaviorChecks.synchronization();}
    @Test void reconnect(){RoomBehaviorChecks.reconnect();}
    @Test void security(){RoomBehaviorChecks.security();}
    @Test void socialAndSwitch(){RoomBehaviorChecks.socialAndSwitch();}
    @Test void concurrentLastSeat()throws Exception{RoomBehaviorChecks.concurrentLastSeat();}
    @Test void guestsAndModeration()throws Exception{RoomBehaviorChecks.guestsAndModeration();}
    @Test void creationSeedAndRelay(){RoomBehaviorChecks.creationSeedAndRelay();}
    @Test void guestStreaming(){RoomBehaviorChecks.guestStreaming();}
    @Test void load(){RoomBehaviorChecks.load();}
}
