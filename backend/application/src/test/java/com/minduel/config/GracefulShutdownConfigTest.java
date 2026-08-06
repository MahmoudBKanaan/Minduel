package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.minduel.config.GracefulShutdownConfig.GracefulShutdownCoordinator;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class GracefulShutdownConfigTest {

    @Test
    void beginShutdownStopsNewWorkDrainsHttpAndPreservesBattles() {
        LiveWorkAdmission admission = new LiveWorkAdmission();
        BattleDrainPort battleDrain = mock(BattleDrainPort.class);
        when(battleDrain.awaitActiveBattlesDurable(Duration.ofSeconds(30))).thenReturn(true);
        GracefulShutdownCoordinator coordinator =
                new GracefulShutdownCoordinator(admission, battleDrain, Duration.ofSeconds(30));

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
        var ordered = inOrder(battleDrain);
        ordered.verify(battleDrain).markInstanceDraining();
        ordered.verify(battleDrain).awaitActiveBattlesDurable(Duration.ofSeconds(30));
        ordered.verify(battleDrain).markInstanceTerminated();

        // Idempotent
        coordinator.beginShutdown();
        assertTrue(coordinator.isShutdownStarted());

        assertThrows(IllegalStateException.class, () -> admission.requireAccepting("queue-join"));
    }

    @Test
    void refusesCleanTerminationWhenBattleStateIsNotDurable() {
        LiveWorkAdmission admission = new LiveWorkAdmission();
        BattleDrainPort battleDrain = mock(BattleDrainPort.class);
        when(battleDrain.awaitActiveBattlesDurable(Duration.ofSeconds(30))).thenReturn(false);
        GracefulShutdownCoordinator coordinator =
                new GracefulShutdownCoordinator(admission, battleDrain, Duration.ofSeconds(30));
        assertThrows(IllegalStateException.class, coordinator::beginShutdown);
        assertEquals("BLOCKED_UNDURABLE_BATTLE_STATE", coordinator.lastPhase());
    }

    @Test
    void defaultDrainTimeoutIsSixtySeconds() {
        assertEquals(Duration.ofSeconds(60), GracefulShutdownConfig.DEFAULT_DRAIN_TIMEOUT);
    }

    @Test
    void drainingRejectsQueueMatchAssignmentAndWebSocketUpgradeButNotExistingCommands() {
        HttpServletRequest queue = mock(HttpServletRequest.class);
        when(queue.getRequestURI()).thenReturn("/queues/random");
        assertTrue(GracefulShutdownConfig.isNewLiveWork(queue));

        HttpServletRequest match = mock(HttpServletRequest.class);
        when(match.getRequestURI()).thenReturn("/matches/123/accept");
        assertTrue(GracefulShutdownConfig.isNewLiveWork(match));

        HttpServletRequest websocket = mock(HttpServletRequest.class);
        when(websocket.getHeader("Upgrade")).thenReturn("websocket");
        assertTrue(GracefulShutdownConfig.isNewLiveWork(websocket));

        HttpServletRequest activeBattleCommand = mock(HttpServletRequest.class);
        when(activeBattleCommand.getRequestURI()).thenReturn("/battles/123/score");
        assertFalse(GracefulShutdownConfig.isNewLiveWork(activeBattleCommand));
    }
}
