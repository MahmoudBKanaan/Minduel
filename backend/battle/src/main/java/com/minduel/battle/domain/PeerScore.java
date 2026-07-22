package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable peer score: integer {@code 0..10} assigned by the listener/scorer to the opponent's
 * answer (KB §14.3 / BR-017 / D-011).
 *
 * <p>Includes scorer, recipient, round linkage and lock/reveal state. Scores are locked before
 * either received value is revealed.
 */
public record PeerScore(
        UUID id,
        UUID battleId,
        UUID battleRoundId,
        UUID answerTurnId,
        UUID scorerParticipantId,
        UUID recipientParticipantId,
        short score,
        UUID clientCommandId,
        Instant submittedAt,
        Instant lockedAt,
        Instant revealedAt) {

    /** Server lock/reveal lifecycle for a peer score. */
    public enum LockState {
        /** Submitted and locked (concealed from opponent until simultaneous reveal). */
        LOCKED,
        /** Both scores locked and this score has been revealed to participants. */
        REVEALED
    }

    public static final int MIN_SCORE = 0;
    public static final int MAX_SCORE = 10;

    public PeerScore {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(battleRoundId, "battleRoundId");
        Objects.requireNonNull(answerTurnId, "answerTurnId");
        Objects.requireNonNull(scorerParticipantId, "scorerParticipantId");
        Objects.requireNonNull(recipientParticipantId, "recipientParticipantId");
        Objects.requireNonNull(clientCommandId, "clientCommandId");
        Objects.requireNonNull(submittedAt, "submittedAt");
        Objects.requireNonNull(lockedAt, "lockedAt");
        if (score < MIN_SCORE || score > MAX_SCORE) {
            throw new IllegalArgumentException("score must be between 0 and 10");
        }
        if (scorerParticipantId.equals(recipientParticipantId)) {
            throw new IllegalArgumentException("scorer and recipient must differ");
        }
        if (lockedAt.isBefore(submittedAt)) {
            throw new IllegalArgumentException("lockedAt cannot precede submittedAt");
        }
        if (revealedAt != null && revealedAt.isBefore(lockedAt)) {
            throw new IllegalArgumentException("revealedAt cannot precede lockedAt");
        }
    }

    /**
     * Locks a new peer score immediately (server authority). {@code score} is the integer 0..10
     * from the listener for the opponent speaker's answer.
     */
    public static PeerScore lock(
            UUID id,
            UUID battleId,
            UUID battleRoundId,
            UUID answerTurnId,
            UUID scorerParticipantId,
            UUID recipientParticipantId,
            int score,
            UUID clientCommandId,
            Instant submittedAt) {
        if (score < MIN_SCORE || score > MAX_SCORE) {
            throw new IllegalArgumentException("score must be between 0 and 10");
        }
        Instant at = Objects.requireNonNull(submittedAt, "submittedAt");
        return new PeerScore(
                id,
                battleId,
                battleRoundId,
                answerTurnId,
                scorerParticipantId,
                recipientParticipantId,
                (short) score,
                clientCommandId,
                at,
                at,
                null);
    }

    public int scoreValue() {
        return score;
    }

    /** Round linkage (persistence key for the battle round row). */
    public UUID roundId() {
        return battleRoundId;
    }

    public UUID scorer() {
        return scorerParticipantId;
    }

    public UUID recipient() {
        return recipientParticipantId;
    }

    public LockState lockState() {
        return revealedAt == null ? LockState.LOCKED : LockState.REVEALED;
    }

    public boolean isLocked() {
        return lockState() == LockState.LOCKED || lockState() == LockState.REVEALED;
    }

    public boolean isRevealed() {
        return lockState() == LockState.REVEALED;
    }

    /** Marks this score revealed (simultaneous reveal after both locked). */
    public PeerScore reveal(Instant revealedAt) {
        Objects.requireNonNull(revealedAt, "revealedAt");
        if (this.revealedAt != null) {
            return this;
        }
        return new PeerScore(
                id,
                battleId,
                battleRoundId,
                answerTurnId,
                scorerParticipantId,
                recipientParticipantId,
                score,
                clientCommandId,
                submittedAt,
                lockedAt,
                revealedAt);
    }
}
