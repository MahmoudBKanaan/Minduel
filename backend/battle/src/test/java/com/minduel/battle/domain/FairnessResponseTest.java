package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.FairnessResponse.Verdict;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class FairnessResponseTest {
    private static final Instant T0 = Instant.parse("2026-07-22T19:00:00Z");

    @Test
    void modelsFairUnfairAndNoResponseByRecipient() {
        UUID recipient = UUID.randomUUID();
        UUID peerScoreId = UUID.randomUUID();

        FairnessResponse fair = FairnessResponse.submit(
                UUID.randomUUID(), peerScoreId, recipient, Verdict.FAIR, UUID.randomUUID(), T0);
        assertEquals(Verdict.FAIR, fair.verdict());
        assertFalse(fair.strikeGenerated());
        assertFalse(fair.generatesStrike());
        assertEquals(recipient, fair.recipient());

        FairnessResponse unfair = FairnessResponse.submit(
                UUID.randomUUID(), peerScoreId, recipient, Verdict.UNFAIR, UUID.randomUUID(), T0);
        assertEquals(Verdict.UNFAIR, unfair.verdict());
        assertTrue(unfair.strikeGenerated());
        assertTrue(unfair.generatesStrike());

        FairnessResponse timeout = FairnessResponse.noResponse(
                UUID.randomUUID(), peerScoreId, recipient, UUID.randomUUID(), T0);
        assertEquals(Verdict.NO_RESPONSE, timeout.verdict());
        assertTrue(timeout.isNoResponse());
        assertFalse(timeout.strikeGenerated());
    }

    @Test
    void onlyUnfairMayGenerateStrike() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new FairnessResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "FAIR",
                        UUID.randomUUID(),
                        T0,
                        true));
        assertThrows(
                IllegalArgumentException.class,
                () -> new FairnessResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "NO_RESPONSE",
                        UUID.randomUUID(),
                        T0,
                        true));
        assertThrows(
                IllegalArgumentException.class,
                () -> new FairnessResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "MAYBE",
                        UUID.randomUUID(),
                        T0,
                        false));
    }
}
