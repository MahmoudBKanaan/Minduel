package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal peer-score row; never return this persistence entity from an API. */
@Entity
@Table(name = "peer_score", schema = "minduel")
public class PeerScoreEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "battle_id", nullable = false, updatable = false)
    private UUID battleId;

    @Column(name = "battle_round_id", nullable = false, updatable = false)
    private UUID battleRoundId;

    @Column(name = "answer_turn_id", nullable = false, updatable = false)
    private UUID answerTurnId;

    @Column(name = "scorer_participant_id", nullable = false, updatable = false)
    private UUID scorerParticipantId;

    @Column(name = "recipient_participant_id", nullable = false, updatable = false)
    private UUID recipientParticipantId;

    @Column(name = "score", nullable = false, updatable = false)
    private short score;

    @Column(name = "client_command_id", nullable = false, updatable = false)
    private UUID clientCommandId;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "locked_at", nullable = false, updatable = false)
    private Instant lockedAt;

    @Column(name = "revealed_at")
    private Instant revealedAt;

    protected PeerScoreEntity() {}

    public PeerScoreEntity(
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
        this.id = Objects.requireNonNull(id, "id");
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.battleRoundId = Objects.requireNonNull(battleRoundId, "battleRoundId");
        this.answerTurnId = Objects.requireNonNull(answerTurnId, "answerTurnId");
        this.scorerParticipantId = Objects.requireNonNull(scorerParticipantId, "scorerParticipantId");
        this.recipientParticipantId = Objects.requireNonNull(recipientParticipantId, "recipientParticipantId");
        this.score = score;
        this.clientCommandId = Objects.requireNonNull(clientCommandId, "clientCommandId");
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt");
        this.lockedAt = Objects.requireNonNull(lockedAt, "lockedAt");
        this.revealedAt = revealedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBattleId() {
        return battleId;
    }

    public UUID getBattleRoundId() {
        return battleRoundId;
    }

    public UUID getAnswerTurnId() {
        return answerTurnId;
    }

    public UUID getScorerParticipantId() {
        return scorerParticipantId;
    }

    public UUID getRecipientParticipantId() {
        return recipientParticipantId;
    }

    public short getScore() {
        return score;
    }

    public UUID getClientCommandId() {
        return clientCommandId;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public Instant getLockedAt() {
        return lockedAt;
    }

    public Instant getRevealedAt() {
        return revealedAt;
    }
}
