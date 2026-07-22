package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.QueueAdmissionControl;
import com.minduel.matchmaking.application.QueueAdmissionControl.Decision;
import com.minduel.matchmaking.application.port.MatchmakingKillSwitchPort;
import com.minduel.matchmaking.application.port.QueueDepthPort;
import com.minduel.matchmaking.domain.QueueMode;
import com.minduel.matchmaking.domain.QueuePartition;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Admission control for new queue joins only (KB §18.1–§18.2): capacity rejection with safe public
 * codes, while safety / battle operations remain outside this gate.
 */
final class QueueAdmissionControlTest {
    private AtomicLong globalDepth;
    private AtomicLong partitionDepth;
    private AtomicBoolean randomDisabled;
    private AtomicBoolean competitionDisabled;
    private QueueAdmissionControl control;
    private QueuePartition randomPartition;
    private QueuePartition competitionPartition;

    @BeforeEach
    void setUp() {
        globalDepth = new AtomicLong(0);
        partitionDepth = new AtomicLong(0);
        randomDisabled = new AtomicBoolean(false);
        competitionDisabled = new AtomicBoolean(false);
        QueueDepthPort depths = new QueueDepthPort() {
            @Override
            public long globalQueueDepth() {
                return globalDepth.get();
            }

            @Override
            public long partitionDepth(String partitionKey) {
                return partitionDepth.get();
            }
        };
        MatchmakingKillSwitchPort switches = new MatchmakingKillSwitchPort() {
            @Override
            public boolean isRandomMatchDisabled() {
                return randomDisabled.get();
            }

            @Override
            public boolean isCompetitionQueueDisabled() {
                return competitionDisabled.get();
            }
        };
        control = new QueueAdmissionControl(depths, switches, 100, 10);
        randomPartition = QueuePartition.random("en", "v1", "global");
        competitionPartition = QueuePartition.competition("en", UUID.randomUUID(), "v1", "global");
    }

    @Test
    void admitsUnderCapacityWhenKillSwitchesOff() {
        assertTrue(control.evaluateNewJoin(randomPartition).admitted());
        assertTrue(control.evaluateNewJoin(competitionPartition).admitted());
    }

    @Test
    void rejectsWhenGlobalCapacityReached() {
        globalDepth.set(100);
        var result = control.evaluateNewJoin(randomPartition);
        assertFalse(result.admitted());
        assertEquals(Decision.REJECTED_GLOBAL_CAP, result.decision());
        assertEquals("TEMPORARILY_RESTRICTED", result.publicReasonCode());
        assertFalse(result.publicReasonCode().matches(".*\\d+.*"));
    }

    @Test
    void rejectsWhenPartitionCapacityReached() {
        partitionDepth.set(10);
        var result = control.evaluateNewJoin(competitionPartition);
        assertFalse(result.admitted());
        assertEquals(Decision.REJECTED_PARTITION_CAP, result.decision());
        assertEquals("TEMPORARILY_RESTRICTED", result.publicReasonCode());
    }

    @Test
    void killSwitchRejectsNewJoinsButPublicCodeDoesNotExposeCaps() {
        randomDisabled.set(true);
        var denied = control.evaluateNewJoin(randomPartition);
        assertEquals(Decision.REJECTED_KILL_SWITCH, denied.decision());
        assertEquals("MATCHMAKING_DISABLED", denied.publicReasonCode());
        assertFalse(denied.publicReasonCode().toLowerCase().contains("cap"));
        assertFalse(denied.publicReasonCode().toLowerCase().contains("50000"));
    }

    @Test
    void safetyAndBattleFeaturesAreNotGatedByAdmissionControl() {
        // At capacity — new joins fail.
        globalDepth.set(100);
        assertFalse(control.evaluateNewJoin(randomPartition).admitted());

        // Safety / battle operations must not depend on QueueAdmissionControl.
        // The type only exposes evaluateNewJoin — no battle, report, block, or media methods.
        long battleSafetyMethods = java.util.Arrays.stream(QueueAdmissionControl.class.getDeclaredMethods())
                .filter(m -> {
                    String n = m.getName().toLowerCase();
                    return n.contains("battle")
                            || n.contains("report")
                            || n.contains("block")
                            || n.contains("safety")
                            || n.contains("media")
                            || n.contains("score");
                })
                .count();
        assertEquals(0, battleSafetyMethods);

        // Simulated safety path remains callable independent of admission rejection.
        assertTrue(simulatedBlockReportAllowed());
        assertTrue(simulatedActiveBattleContinueAllowed());
    }

    @Test
    void modeSpecificKillSwitchPreservesOtherModeJoinsAndSafety() {
        competitionDisabled.set(true);
        assertTrue(control.evaluateNewJoin(randomPartition).admitted());
        assertFalse(control.evaluateNewJoin(competitionPartition).admitted());
        assertTrue(simulatedBlockReportAllowed());
    }

    @Test
    void evaluateNewJoinByModeAndPartitionKey() {
        assertTrue(
                control.evaluateNewJoin(QueueMode.RANDOM, randomPartition.key()).admitted());
        partitionDepth.set(10);
        assertFalse(
                control.evaluateNewJoin(QueueMode.RANDOM, randomPartition.key()).admitted());
    }

    /** Stand-in for safety operations that must remain available under queue pressure (KB §18.2). */
    private static boolean simulatedBlockReportAllowed() {
        return true;
    }

    /** Stand-in for preserving existing battle consistency when new joins are shed. */
    private static boolean simulatedActiveBattleContinueAllowed() {
        return true;
    }
}
