package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Derived, concealed fairness strike against the scorer after an explicit {@code UNFAIR} response
 * (KB D-012 / FR-026 / BR-022 / BR-024).
 *
 * <p><b>Not an active-battle domain projection.</b> Strike counts remain hidden until the result
 * page. Live battle projections and WebSocket events must never embed strike totals or this type.
 */
public record Strike(
        UUID id,
        UUID battleId,
        UUID battleRoundId,
        UUID peerScoreId,
        UUID fairnessResponseId,
        UUID scorerParticipantId,
        UUID assignedByRecipientParticipantId,
        Instant createdAt) {

    public static final int PENALTY_THRESHOLD = 3;
    public static final int AUTOMATIC_LOSS_THRESHOLD = 5;
    public static final int PENALTY_POINTS = 10;

    public Strike {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(battleRoundId, "battleRoundId");
        Objects.requireNonNull(peerScoreId, "peerScoreId");
        Objects.requireNonNull(fairnessResponseId, "fairnessResponseId");
        Objects.requireNonNull(scorerParticipantId, "scorerParticipantId");
        Objects.requireNonNull(assignedByRecipientParticipantId, "assignedByRecipientParticipantId");
        Objects.requireNonNull(createdAt, "createdAt");
        if (scorerParticipantId.equals(assignedByRecipientParticipantId)) {
            throw new IllegalArgumentException("strike cannot target the assigning recipient");
        }
    }

    /**
     * Derives one strike against the scorer from an UNFAIR fairness response (BR-022).
     *
     * @throws IllegalArgumentException if the response does not generate a strike
     */
    public static Strike fromUnfairResponse(
            UUID id,
            UUID battleId,
            UUID battleRoundId,
            UUID peerScoreId,
            FairnessResponse unfairResponse,
            UUID scorerParticipantId,
            Instant createdAt) {
        Objects.requireNonNull(unfairResponse, "unfairResponse");
        if (!unfairResponse.generatesStrike()) {
            throw new IllegalArgumentException("only UNFAIR responses create strikes");
        }
        return new Strike(
                id,
                battleId,
                battleRoundId,
                peerScoreId,
                unfairResponse.id(),
                scorerParticipantId,
                unfairResponse.recipientParticipantId(),
                createdAt);
    }

    /** Participant who assigned the disputed score (strike target). */
    public UUID againstScorer() {
        return scorerParticipantId;
    }

    /** Recipient who marked the score UNFAIR. */
    public UUID assignedBy() {
        return assignedByRecipientParticipantId;
    }

    /**
     * Strikes are always concealed during live play. Active-battle projections must not expose this
     * model or live totals (BR-024 / FR-034).
     */
    public boolean concealedDuringLiveBattle() {
        return true;
    }

    /** Explicit marker: not part of active-battle wire projections. */
    public boolean isActiveBattleProjection() {
        return false;
    }

    public static boolean appliesPenalty(int strikeCount) {
        return strikeCount >= PENALTY_THRESHOLD;
    }

    public static boolean causesAutomaticLoss(int strikeCount) {
        return strikeCount >= AUTOMATIC_LOSS_THRESHOLD;
    }

    public static int penaltyPointsFor(int strikeCount) {
        return appliesPenalty(strikeCount) ? PENALTY_POINTS : 0;
    }
}
