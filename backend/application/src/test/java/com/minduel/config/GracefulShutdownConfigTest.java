package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.config.GracefulShutdownConfig.GracefulShutdownCoordinator;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class GracefulShutdownConfigTest {

    @Test
    void beginShutdownStopsNewWorkDrainsHttpAndPreservesBattles() {
        LiveWorkAdmission admission = new LiveWorkAdmission();
        GracefulShutdownCoordinator coordinator =
                new GracefulShutdownCoordinator(admission, Duration.ofSeconds(30));

        assertTrue(admission.isAcceptingNewWork());
        assertFalse(coordinator.isShutdownStarted());

        coordinator.beginShutdown();

        assertTrue(coordinator.isShutdownStarted());
        assertTrue(coordinator.isNewWorkStopped());
        assertTrue(coordinator.isHttpDrainRequested());
        assertTrue(coordinator.isBattleStatePreservationRequested());
        assertFalse(admission.isAcceptingNewWork());
        assertEquals("EXIT_READY", coordinator.lastPhase());
        assertEquals(Duration.ofSeconds(30), coordinator.drainTimeout());

        // Idempotent
        coordinator.beginShutdown();
        assertTrue(coordinator.isShutdownStarted());

        assertThrows(IllegalStateException.class, () -> admission.requireAccepting("queue-join"));
    }

    @Test
    void defaultDrainTimeoutIsSixtySeconds() {
        assertEquals(Duration.ofSeconds(60), GracefulShutdownConfig.DEFAULT_DRAIN_TIMEOUT);
    }
}
