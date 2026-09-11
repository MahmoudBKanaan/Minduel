package com.minduel.common.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.feature.KillSwitchLifecyclePolicy.Disposition;
import com.minduel.common.feature.KillSwitchLifecyclePolicy.Stage;
import java.util.Set;
import org.junit.jupiter.api.Test;

class KillSwitchLifecycleIntegrationTest {

    @Test
    void everySwitchHasAClosedLifecycleDecisionAtEveryStage() {
        KillSwitchLifecyclePolicy lifecycle = new KillSwitchLifecyclePolicy();
        for (KillSwitch killSwitch : KillSwitch.values()) {
            for (Stage stage : Stage.values()) {
                assertNotNull(lifecycle.disposition(killSwitch, stage), killSwitch + " at " + stage);
            }
        }
    }

    @Test
    void everyTypedSwitchOverridesItsFeatureGate() {
        for (KillSwitch killSwitch : KillSwitch.values()) {
            FeatureGateService gates = new FeatureGateService();
            gates.replaceActiveKillSwitches(Set.of(killSwitch));
            String feature =
                    switch (killSwitch) {
                        case RANDOM_MATCHING -> "random_matching";
                        case COMPETITION_QUEUES -> "competition_queues";
                        case NEW_BATTLES -> "new_battles";
                        case MEDIA_GRANTS -> "media_grants";
                        case PEER_SCORING -> "peer_scoring";
                        case PROGRESSION -> "progression";
                        case CATALOGUE -> "catalogue";
                        case OPTIONAL_ANALYTICS -> "optional_analytics";
                        case MAINTENANCE_MODE -> "account.security";
                    };
            gates.setFeatureFlag(feature, true);
            assertFalse(gates.evaluate(feature).allowed(), killSwitch.name());
            assertTrue(gates.evaluate(feature).killSwitchOverride(), killSwitch.name());
        }
    }

    @Test
    void activationDuringCriticalStagesPreservesIntegrity() {
        KillSwitchLifecyclePolicy lifecycle = new KillSwitchLifecyclePolicy();

        assertEquals(
                Disposition.RELEASE_RESERVATION_SAFELY,
                lifecycle.disposition(KillSwitch.NEW_BATTLES, Stage.RESERVATION));
        assertEquals(
                Disposition.PAUSE_OR_TERMINATE_SAFELY,
                lifecycle.disposition(KillSwitch.PEER_SCORING, Stage.ACTIVE_BATTLE));
        assertEquals(
                Disposition.QUEUE_DURABLE_PENDING, lifecycle.disposition(KillSwitch.PROGRESSION, Stage.FINALISATION));
        assertEquals(
                Disposition.HOLD_RECONCILIATION, lifecycle.disposition(KillSwitch.PROGRESSION, Stage.RECONCILIATION));
        assertEquals(
                Disposition.COMPLETE_FINAL_RESULT,
                lifecycle.disposition(KillSwitch.MAINTENANCE_MODE, Stage.FINALISATION));
    }
}
