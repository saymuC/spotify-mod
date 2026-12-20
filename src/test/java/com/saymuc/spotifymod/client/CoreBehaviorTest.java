package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;

class CoreBehaviorTest {
    @Test void evictionAndReload() { CoreBehaviorChecks.evictionAndReload(); }
    @Test void failuresExpireAndStayBounded() { CoreBehaviorChecks.failuresExpireAndStayBounded(); }
    @Test void searchOutcomes() { CoreBehaviorChecks.searchOutcomes(); }
    @Test void shareLinks() { CoreBehaviorChecks.shareLinks(); }
    @Test void clockBehavior() { CoreBehaviorChecks.clockBehavior(); }
    @Test void stateAndWrapping() { CoreBehaviorChecks.stateAndWrapping(); }
}
