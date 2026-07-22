package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        competitionPartition = QueuePartition.competition(
                "en", UUID.randomUUID(), "v1", "global");
    }

    @Test
    void admitsWhenUnderCapsAndKillSwitchesOff() {
        assertTrue(control.evaluateNewJoin(randomPartition).admitted());
        assertTrue(control.evaluateNewJoin(competitionPartition).admitted());
    }

    @Test
    void rejectsWhenGlobalCapReached() {
        globalDepth.set(100);
        var result = control.evaluateNewJoin(randomPartition);
        assertFalse(result.admitted());
        assertEquals(Decision.REJECTED_GLOBAL_CAP, result.decision());
        assertEquals("TEMPORARILY_RESTRICTED", result.publicReasonCode());
    }

    @Test
    void rejectsWhenPartitionCapReached() {
        partitionDepth.set(10);
        var result = control.evaluateNewJoin(randomPartition);
        assertFalse(result.admitted());
        assertEquals(Decision.REJECTED_PARTITION_CAP, result.decision());
        assertEquals("TEMPORARILY_RESTRICTED", result.publicReasonCode());
    }

    @Test
    void killSwitchBlocksOnlyMatchingMode() {
        randomDisabled.set(true);
        assertEquals(
                Decision.REJECTED_KILL_SWITCH,
                control.evaluateNewJoin(randomPartition).decision());
        assertTrue(control.evaluateNewJoin(competitionPartition).admitted());

        randomDisabled.set(false);
        competitionDisabled.set(true);
        assertTrue(control.evaluateNewJoin(randomPartition).admitted());
        assertEquals(
                Decision.REJECTED_KILL_SWITCH,
                control.evaluateNewJoin(competitionPartition).decision());
    }

    @Test
    void publicReasonCodesDoNotLeakThresholds() {
        globalDepth.set(100);
        String code = control.evaluateNewJoin(randomPartition).publicReasonCode();
        assertFalse(code.matches(".*\\d+.*"));
        assertFalse(code.toLowerCase().contains("threshold"));
        assertFalse(code.toLowerCase().contains("cap"));
    }

    @Test
    void admissionApiIsOnlyForNewQueueJoinsNotBattlesOrSafety() {
        // Contract: no methods named for battle, report, block, or safety — those paths must not use this type.
        assertTrue(
                java.util.Arrays.stream(QueueAdmissionControl.class.getMethods())
                        .filter(m -> m.getDeclaringClass() == QueueAdmissionControl.class)
                        .allMatch(m -> {
                            String n = m.getName().toLowerCase();
                            return !n.contains("battle")
                                    && !n.contains("report")
                                    && !n.contains("block")
                                    && !n.contains("safety");
                        }));
        assertTrue(control.evaluateNewJoin(QueueMode.RANDOM, randomPartition.key()).admitted());
    }

    @Test
    void rejectsInvalidCaps() {
        QueueDepthPort depths = new QueueDepthPort() {
            @Override
            public long globalQueueDepth() {
                return 0;
            }

            @Override
            public long partitionDepth(String partitionKey) {
                return 0;
            }
        };
        MatchmakingKillSwitchPort off = new MatchmakingKillSwitchPort() {
            @Override
            public boolean isRandomMatchDisabled() {
                return false;
            }

            @Override
            public boolean isCompetitionQueueDisabled() {
                return false;
            }
        };
        assertThrows(IllegalArgumentException.class, () -> new QueueAdmissionControl(depths, off, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new QueueAdmissionControl(depths, off, 10, 20));
    }
}
