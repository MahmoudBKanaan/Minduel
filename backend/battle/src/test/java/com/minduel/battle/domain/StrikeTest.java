package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class StrikeTest {
    private static final Instant T0 = Instant.parse("2026-07-22T19:00:00Z");

    @Test
    void representsConcealedStrikeAgainstScorerNotActiveBattleProjection() {
        UUID scorer = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        FairnessResponse unfair = FairnessResponse.submit(
                UUID.randomUUID(),
                UUID.randomUUID(),
                recipient,
                FairnessResponse.Verdict.UNFAIR,
                UUID.randomUUID(),
                T0);

        Strike strike = Strike.fromUnfairResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                unfair.peerScoreId(),
                unfair,
                scorer,
                T0);

        assertEquals(scorer, strike.againstScorer());
        assertEquals(recipient, strike.assignedBy());
        assertTrue(strike.concealedDuringLiveBattle());
        assertFalse(strike.isActiveBattleProjection());
        assertEquals(unfair.id(), strike.fairnessResponseId());
    }

    @Test
    void fairAndNoResponseDoNotCreateStrikes() {
        UUID recipient = UUID.randomUUID();
        FairnessResponse fair = FairnessResponse.submit(
                UUID.randomUUID(),
                UUID.randomUUID(),
                recipient,
                FairnessResponse.Verdict.FAIR,
                UUID.randomUUID(),
                T0);
        assertThrows(
                IllegalArgumentException.class,
                () -> Strike.fromUnfairResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        fair.peerScoreId(),
                        fair,
                        UUID.randomUUID(),
                        T0));

        FairnessResponse no = FairnessResponse.noResponse(
                UUID.randomUUID(), UUID.randomUUID(), recipient, UUID.randomUUID(), T0);
        assertThrows(
                IllegalArgumentException.class,
                () -> Strike.fromUnfairResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        no.peerScoreId(),
                        no,
                        UUID.randomUUID(),
                        T0));
    }

    @Test
    void penaltyAndAutomaticLossThresholds() {
        assertFalse(Strike.appliesPenalty(2));
        assertTrue(Strike.appliesPenalty(3));
        assertEquals(10, Strike.penaltyPointsFor(3));
        assertEquals(0, Strike.penaltyPointsFor(2));
        assertFalse(Strike.causesAutomaticLoss(4));
        assertTrue(Strike.causesAutomaticLoss(5));
    }

    @Test
    void cannotStrikeSelf() {
        UUID same = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> new Strike(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        same,
                        same,
                        T0));
    }
}
