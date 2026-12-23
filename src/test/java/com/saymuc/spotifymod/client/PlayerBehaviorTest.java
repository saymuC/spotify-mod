package com.saymuc.spotifymod.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTimeout;
import java.time.Duration;

class PlayerBehaviorTest {
    @Test void transparentAndTransport(){PlayerBehaviorChecks.transparentAndTransport();}
    @Test void transportBackoffAndCancellation(){PlayerBehaviorChecks.transportBackoffAndCancellation();}
    @Test void storedLoginFailurePolicy(){PlayerBehaviorChecks.storedLoginFailurePolicy();}
    @Test void shortcutLabelPreferences(){PlayerBehaviorChecks.shortcutLabelPreferences();}
    @Test void connectionNoticeOrdering(){PlayerBehaviorChecks.connectionNoticeOrdering();}
    @Test void autoplayRecoveryAfterOutage(){PlayerBehaviorChecks.autoplayRecoveryAfterOutage();}
    @Test void transientPlaylistRetry(){PlayerBehaviorChecks.transientPlaylistRetry();}
    @Test void playlistCatalogRetainsRows(){PlayerBehaviorChecks.playlistCatalogRetainsRows();}
    @Test void nextLyricsCache() { PlayerBehaviorChecks.nextLyricsCache(); }
    @Test void windowAndRecovery() { PlayerBehaviorChecks.windowAndRecovery(); }
    @Test void customCanvasAndPalette() { PlayerBehaviorChecks.customCanvasAndPalette(); }
    @Test void elementColors() { PlayerBehaviorChecks.elementColors(); }
    @Test void playlistQueue() { PlayerBehaviorChecks.playlistQueue(); }
    @Test void playingIndicator() { PlayerBehaviorChecks.playingIndicator(); }
    @Test void simpleFormatAndPreservation() { PlayerBehaviorChecks.simpleFormatAndPreservation(); }
    @Test void playlistCache() { PlayerBehaviorChecks.playlistCache(); }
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
