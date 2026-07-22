package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.battle.domain.BattleInvariant.InvariantViolationException;
import com.minduel.battle.domain.BattleInvariant.Violation;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class BattleInvariantTest {
    private static final Instant NOW = Instant.parse("2026-07-21T16:00:00Z");

    @Test
    void requiresExactlyTwoParticipantsWithSeatsAAndB() {
        UUID battleId = UUID.randomUUID();
        BattleParticipant a = participant(battleId, "A");
        BattleParticipant b = participant(battleId, "B");
        assertDoesNotThrow(() -> BattleInvariant.requireExactlyTwoParticipants(List.of(a, b)));

        InvariantViolationException tooFew = assertThrows(
                InvariantViolationException.class,
                () -> BattleInvariant.requireExactlyTwoParticipants(List.of(a)));
        assertEquals(Violation.NOT_EXACTLY_TWO_PARTICIPANTS, tooFew.violation());

        BattleParticipant dupSeat = participant(battleId, "A");
        assertThrows(
                InvariantViolationException.class,
                () -> BattleInvariant.requireExactlyTwoParticipants(List.of(a, dupSeat)));
    }

    @Test
    void rejectsMultipleActiveRounds() {
        UUID battleId = UUID.randomUUID();
        BattleRound r1 = round(battleId, 1, "ANSWERING");
        BattleRound r2 = round(battleId, 2, "ANSWERING");
        assertThrows(
                InvariantViolationException.class,
                () -> BattleInvariant.requireAtMostOneActiveRound(List.of(r1, r2)));
        assertDoesNotThrow(
                () -> BattleInvariant.requireAtMostOneActiveRound(List.of(r1, round(battleId, 2, "COMPLETED"))));
    }

    @Test
    void legalSpeakerAndListenerFollowOddEvenRule() {
        assertDoesNotThrow(() -> BattleInvariant.requireLegalSpeaker(1, ParticipantSeat.A, true));
        assertThrows(
                InvariantViolationException.class,
                () -> BattleInvariant.requireLegalSpeaker(1, ParticipantSeat.B, true));
        assertDoesNotThrow(() -> BattleInvariant.requireLegalListener(1, ParticipantSeat.B, true));
        assertThrows(
                InvariantViolationException.class,
                () -> BattleInvariant.requireLegalListener(1, ParticipantSeat.A, true));
    }

    @Test
    void noEarlyRevealBeforeBothScoresLocked() {
        assertThrows(
                InvariantViolationException.class, () -> BattleInvariant.requireNoEarlyReveal(1, true));
        assertDoesNotThrow(() -> BattleInvariant.requireNoEarlyReveal(2, true));
        assertDoesNotThrow(() -> BattleInvariant.requireNoEarlyReveal(0, false));
    }

    @Test
    void oneFairnessResponsePerParticipant() {
        UUID account = UUID.randomUUID();
        assertDoesNotThrow(() -> BattleInvariant.requireOneFairnessResponse(Set.of(), account));
        assertThrows(
                InvariantViolationException.class,
                () -> BattleInvariant.requireOneFairnessResponse(Set.of(account), account));
    }

    @Test
    void finalisationOnceAndSequence() {
        assertThrows(
                InvariantViolationException.class,
                () -> BattleInvariant.requireNotFinalised(BattleState.COMPLETED));
        assertDoesNotThrow(() -> BattleInvariant.requireNotFinalised(BattleState.ACTIVE));
        assertThrows(
                InvariantViolationException.class, () -> BattleInvariant.requireExpectedSequence(3, 2));
        assertDoesNotThrow(() -> BattleInvariant.requireExpectedSequence(3, 3));
    }

    private static BattleParticipant participant(UUID battleId, String seat) {
        return new BattleParticipant(
                UUID.randomUUID(),
                battleId,
                UUID.randomUUID(),
                seat,
                "Alias" + seat,
                UUID.randomUUID(),
                true,
                NOW,
                null);
    }

    private static BattleRound round(UUID battleId, int number, String state) {
        return new BattleRound(
                UUID.randomUUID(),
                battleId,
                number,
                UUID.randomUUID(),
                number % 2 == 1 ? "A" : "B",
                state,
                NOW,
                "COMPLETED".equals(state) ? NOW : null,
                null,
                null,
                null,
                null,
                null);
    }
}
