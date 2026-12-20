package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTimeout;
import java.time.Duration;

class PlayerBehaviorTest {
    @Test void previousPress() { PlayerBehaviorChecks.previousPress(); }
    @Test void keyPressPolicy() { PlayerBehaviorChecks.keyPressPolicy(); }
    @Test void preferences() { PlayerBehaviorChecks.preferences(); }
    @Test void geometryAndHitboxes() { PlayerBehaviorChecks.geometryAndHitboxes(); }
    @Test void dragCapture() { PlayerBehaviorChecks.dragCapture(); }
    @Test void customProfiles() { PlayerBehaviorChecks.customProfiles(); }
    @Test void resizeAndText() { PlayerBehaviorChecks.resizeAndText(); }
    @Test void boundedGeometryPerformance() {
        assertTimeout(Duration.ofSeconds(5), PlayerBehaviorChecks::boundedGeometryPerformance);
    }
}
