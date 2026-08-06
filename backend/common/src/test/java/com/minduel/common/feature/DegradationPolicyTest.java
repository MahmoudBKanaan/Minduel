package com.minduel.common.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DegradationPolicyTest {

    @Test
    void optionalAnalyticsIsTheFirstGracefulDegradationCandidate() {
        DegradationPolicy policy = new DegradationPolicy();

        assertEquals(
                DegradationPolicy.Capability.OPTIONAL_ANALYTICS,
                policy.orderedDisableCandidates().getFirst());
        assertEquals(
                DegradationPolicy.Capability.OPTIONAL_ANALYTICS,
                policy.nextToDisable(Set.of()).orElseThrow());
    }

    @Test
    void canvasMatchingCompetitionAndMediaFollowTheRequiredOrder() {
        DegradationPolicy policy = new DegradationPolicy();

        assertEquals(
                List.of(
                        DegradationPolicy.Capability.OPTIONAL_ANALYTICS,
                        DegradationPolicy.Capability.EXPENSIVE_CANVAS_ASSETS_AND_ACTIVITY_INDICATORS,
                        DegradationPolicy.Capability.NEW_RANDOM_MATCHING,
                        DegradationPolicy.Capability.NEW_COMPETITION_QUEUES,
                        DegradationPolicy.Capability.NEW_MEDIA_ROOMS,
                        DegradationPolicy.Capability.PROGRESSION_APPLICATION),
                policy.orderedDisableCandidates());
        assertTrue(policy.mustDisableBefore(
                DegradationPolicy.Capability.NEW_RANDOM_MATCHING, DegradationPolicy.Capability.NEW_COMPETITION_QUEUES));
        assertTrue(policy.mustDisableBefore(
                DegradationPolicy.Capability.NEW_COMPETITION_QUEUES, DegradationPolicy.Capability.NEW_MEDIA_ROOMS));
    }

    @Test
    void matchingAndMediaDegradationPreserveExistingWork() {
        assertEquals(
                DegradationPolicy.Action.DISABLE,
                DegradationPolicy.Capability.EXPENSIVE_CANVAS_ASSETS_AND_ACTIVITY_INDICATORS.action());
        assertEquals(
                DegradationPolicy.Preservation.ACTIVE_BATTLES,
                DegradationPolicy.Capability.NEW_RANDOM_MATCHING.preservation());
        assertEquals(
                DegradationPolicy.Preservation.ACTIVE_BATTLES,
                DegradationPolicy.Capability.NEW_COMPETITION_QUEUES.preservation());
        assertEquals(DegradationPolicy.Action.LIMIT_NEW, DegradationPolicy.Capability.NEW_MEDIA_ROOMS.action());
        assertEquals(
                DegradationPolicy.Preservation.EXISTING_MEDIA_ROOMS,
                DegradationPolicy.Capability.NEW_MEDIA_ROOMS.preservation());
    }

    @Test
    void progressionQueuesDurableAwardsAndContinuesFinalResults() {
        DegradationPolicy.Capability progression = DegradationPolicy.Capability.PROGRESSION_APPLICATION;

        assertEquals(DegradationPolicy.Action.QUEUE_DURABLE_PENDING, progression.action());
        assertEquals(DegradationPolicy.Preservation.FINAL_RESULTS, progression.preservation());
        assertTrue(progression.automaticDegradationCandidate());
    }

    @Test
    void peerScoringRequiresExplicitKillSwitchAndSafeBattleHandling() {
        DegradationPolicy policy = new DegradationPolicy();
        DegradationPolicy.Capability peerScoring = DegradationPolicy.Capability.PEER_SCORING;

        assertTrue(policy.requiresExplicitKillSwitch(peerScoring));
        assertEquals(DegradationPolicy.Preservation.AFFECTED_BATTLES_SAFE_STATE, peerScoring.preservation());
        assertTrue(!peerScoring.automaticDegradationCandidate());
        assertTrue(!policy.orderedDisableCandidates().contains(peerScoring));
    }

    @Test
    void authenticationAccountSecurityReportAndBlockRemainHighestPriority() {
        DegradationPolicy policy = new DegradationPolicy();
        for (DegradationPolicy.Capability protectedCapability : List.of(
                DegradationPolicy.Capability.AUTHENTICATION,
                DegradationPolicy.Capability.ACCOUNT_SECURITY,
                DegradationPolicy.Capability.REPORT,
                DegradationPolicy.Capability.BLOCK)) {
            assertTrue(policy.isHighestPriorityProtected(protectedCapability));
            assertEquals(DegradationPolicy.Action.PRESERVE, protectedCapability.action());
            assertTrue(!protectedCapability.automaticDegradationCandidate());
            assertTrue(!policy.orderedDisableCandidates().contains(protectedCapability));
        }
    }
}
