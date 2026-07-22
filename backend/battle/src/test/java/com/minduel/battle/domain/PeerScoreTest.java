package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.PeerScore.LockState;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class PeerScoreTest {
    private static final Instant T0 = Instant.parse("2026-07-22T19:00:00Z");

    @Test
    void modelsImmutableScoreZeroToTenWithScorerRecipientRoundAndLockState() {
        UUID scorer = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        UUID roundId = UUID.randomUUID();
        PeerScore score = PeerScore.lock(
                UUID.randomUUID(),
                UUID.randomUUID(),
                roundId,
                UUID.randomUUID(),
                scorer,
                recipient,
                8,
                UUID.randomUUID(),
                T0);

        assertEquals(8, score.scoreValue());
        assertEquals(scorer, score.scorer());
        assertEquals(recipient, score.recipient());
        assertEquals(roundId, score.roundId());
        assertEquals(LockState.LOCKED, score.lockState());
        assertTrue(score.isLocked());
        assertFalse(score.isRevealed());
        assertNull(score.revealedAt());
        assertEquals(T0, score.lockedAt());
    }

    @Test
    void rejectOutOfRangeSelfScoreAndRevealBeforeLock() {
        UUID scorer = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> PeerScore.lock(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        scorer,
                        recipient,
                        11,
                        UUID.randomUUID(),
                        T0));
        assertThrows(
                IllegalArgumentException.class,
                () -> PeerScore.lock(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        scorer,
                        scorer,
                        5,
                        UUID.randomUUID(),
                        T0));
        assertThrows(
                IllegalArgumentException.class,
                () -> new PeerScore(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        scorer,
                        recipient,
                        (short) 5,
                        UUID.randomUUID(),
                        T0,
                        T0.minusSeconds(1),
                        null));
    }

    @Test
    void revealTransitionsLockState() {
        PeerScore locked = PeerScore.lock(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                0,
                UUID.randomUUID(),
                T0);
        PeerScore revealed = locked.reveal(T0.plusSeconds(2));
        assertEquals(LockState.REVEALED, revealed.lockState());
        assertTrue(revealed.isRevealed());
        assertNotNull(revealed.revealedAt());
        assertEquals(0, revealed.scoreValue());
    }
}
