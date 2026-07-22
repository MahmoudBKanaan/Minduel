package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal answer-turn row; never return this persistence entity from an API. */
@Entity
@Table(name = "answer_turn", schema = "minduel")
public class AnswerTurnEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "battle_round_id", nullable = false, updatable = false)
    private UUID battleRoundId;

    @Column(name = "speaker_participant_id", nullable = false, updatable = false)
    private UUID speakerParticipantId;

    @Column(name = "ordinal", nullable = false, updatable = false)
    private short ordinal;

    @Column(name = "state", nullable = false, length = 20)
    private String state;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "timed_out", nullable = false)
    private boolean timedOut;

    protected AnswerTurnEntity() {}

    public AnswerTurnEntity(
            UUID id,
            UUID battleRoundId,
            UUID speakerParticipantId,
            short ordinal,
            String state,
            Instant startedAt,
            Instant completedAt,
            boolean timedOut) {
        this.id = Objects.requireNonNull(id, "id");
        this.battleRoundId = Objects.requireNonNull(battleRoundId, "battleRoundId");
        this.speakerParticipantId = Objects.requireNonNull(speakerParticipantId, "speakerParticipantId");
        this.ordinal = ordinal;
        this.state = Objects.requireNonNull(state, "state");
        this.startedAt = startedAt;
        this.completedAt = completedAt;
        this.timedOut = timedOut;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBattleRoundId() {
        return battleRoundId;
    }

    public UUID getSpeakerParticipantId() {
        return speakerParticipantId;
    }

    public short getOrdinal() {
        return ordinal;
    }

    public String getState() {
        return state;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public boolean isTimedOut() {
        return timedOut;
    }
}
