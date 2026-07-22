package com.minduel.battle.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Centralised battle invariants (KB §14 / BR-001-style single-context discipline inside a battle).
 *
 * <ul>
 *   <li>Exactly two participants (seats A and B)
 *   <li>At most one active (non-completed) round
 *   <li>Legal speaker / listener for the round
 *   <li>No early score reveal before both scores are locked
 *   <li>One fairness response per participant per round
 *   <li>Finalisation at most once
 * </ul>
 */
public final class BattleInvariant {
    public static final int REQUIRED_PARTICIPANTS = 2;

    public enum Violation {
        NOT_EXACTLY_TWO_PARTICIPANTS,
        DUPLICATE_SEAT,
        DUPLICATE_ACCOUNT,
        MISSING_SEAT_A_OR_B,
        MULTIPLE_ACTIVE_ROUNDS,
        ILLEGAL_SPEAKER,
        ILLEGAL_LISTENER,
        EARLY_SCORE_REVEAL,
        DUPLICATE_FAIRNESS_RESPONSE,
        ALREADY_FINALISED,
        SEQUENCE_MISMATCH
    }

    public static final class InvariantViolationException extends RuntimeException {
        private final Violation violation;

        public InvariantViolationException(Violation violation, String message) {
            super(message);
            this.violation = Objects.requireNonNull(violation, "violation");
        }

        public Violation violation() {
            return violation;
        }
    }

    private BattleInvariant() {}

    public static void requireExactlyTwoParticipants(List<BattleParticipant> participants) {
        Objects.requireNonNull(participants, "participants");
        if (participants.size() != REQUIRED_PARTICIPANTS) {
            throw new InvariantViolationException(
                    Violation.NOT_EXACTLY_TWO_PARTICIPANTS,
                    "battle requires exactly two participants");
        }
        Set<String> seats = new HashSet<>();
        Set<UUID> accounts = new HashSet<>();
        for (BattleParticipant p : participants) {
            if (!seats.add(p.seat())) {
                throw new InvariantViolationException(Violation.DUPLICATE_SEAT, "duplicate seat");
            }
            if (!accounts.add(p.accountId())) {
                throw new InvariantViolationException(Violation.DUPLICATE_ACCOUNT, "duplicate account");
            }
        }
        if (!seats.contains("A") || !seats.contains("B")) {
            throw new InvariantViolationException(Violation.MISSING_SEAT_A_OR_B, "seats A and B required");
        }
    }

    public static void requireAtMostOneActiveRound(List<BattleRound> rounds) {
        Objects.requireNonNull(rounds, "rounds");
        long active = rounds.stream()
                .filter(r -> !"COMPLETED".equals(r.state()) && !"TERMINATED".equals(r.state()))
                .count();
        if (active > 1) {
            throw new InvariantViolationException(
                    Violation.MULTIPLE_ACTIVE_ROUNDS, "at most one active round");
        }
    }

    public static void requireLegalSpeaker(
            int roundNumber, ParticipantSeat speaker, boolean firstAnswerPhase) {
        ParticipantSeat expected = firstAnswerPhase
                ? ParticipantSeat.firstSpeakerForRound(roundNumber)
                : ParticipantSeat.secondSpeakerForRound(roundNumber);
        if (speaker != expected) {
            throw new InvariantViolationException(
                    Violation.ILLEGAL_SPEAKER, "speaker seat illegal for round phase");
        }
    }

    public static void requireLegalListener(
            int roundNumber, ParticipantSeat listener, boolean firstScorePhase) {
        // Listener scores the speaker who just finished.
        ParticipantSeat speaker = firstScorePhase
                ? ParticipantSeat.firstSpeakerForRound(roundNumber)
                : ParticipantSeat.secondSpeakerForRound(roundNumber);
        if (listener != speaker.opponent()) {
            throw new InvariantViolationException(
                    Violation.ILLEGAL_LISTENER, "listener seat illegal for round phase");
        }
    }

    /**
     * Scores may be revealed only after both peer scores are locked (KB §14.3).
     *
     * @param lockedCount number of peer scores locked for the round (0..2)
     * @param revealRequested whether reveal is being attempted
     */
    public static void requireNoEarlyReveal(int lockedCount, boolean revealRequested) {
        if (revealRequested && lockedCount < 2) {
            throw new InvariantViolationException(
                    Violation.EARLY_SCORE_REVEAL, "cannot reveal before both scores locked");
        }
    }

    /**
     * @param existingRespondents account ids that already submitted fairness for the round
     */
    public static void requireOneFairnessResponse(Set<UUID> existingRespondents, UUID respondent) {
        Objects.requireNonNull(existingRespondents, "existingRespondents");
        Objects.requireNonNull(respondent, "respondent");
        if (existingRespondents.contains(respondent)) {
            throw new InvariantViolationException(
                    Violation.DUPLICATE_FAIRNESS_RESPONSE, "fairness already recorded");
        }
    }

    public static void requireNotFinalised(BattleState state) {
        Objects.requireNonNull(state, "state");
        if (state == BattleState.COMPLETED || state == BattleState.TERMINATED) {
            throw new InvariantViolationException(
                    Violation.ALREADY_FINALISED, "battle already finalised");
        }
    }

    public static void requireExpectedSequence(long actualSequence, long expectedSequence) {
        if (actualSequence != expectedSequence) {
            throw new InvariantViolationException(
                    Violation.SEQUENCE_MISMATCH, "expected sequence mismatch");
        }
    }

    public static Optional<BattleParticipant> findSeat(List<BattleParticipant> participants, ParticipantSeat seat) {
        return participants.stream().filter(p -> seat.name().equals(p.seat())).findFirst();
    }
}
