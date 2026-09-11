package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal authoritative round row; never return this persistence entity from an API. */
@Entity
@Table(name = "battle_round", schema = "minduel")
public class BattleRoundEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "battle_id", nullable = false, updatable = false)
    private UUID battleId;

    @Column(name = "round_number", nullable = false, updatable = false)
    private int roundNumber;

    @Column(name = "question_version_id", nullable = false, updatable = false)
    private UUID questionVersionId;

    @Column(name = "first_speaker_seat", nullable = false, updatable = false, length = 1, columnDefinition = "char(1)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String firstSpeakerSeat;

    @Column(name = "state", nullable = false, length = 40)
    private String state;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "answer_deadline")
    private Instant answerDeadline;

    @Column(name = "score_deadline")
    private Instant scoreDeadline;

    @Column(name = "fairness_deadline")
    private Instant fairnessDeadline;

    @Column(name = "discussion_deadline")
    private Instant discussionDeadline;

    @Column(name = "readiness_deadline")
    private Instant readinessDeadline;

    protected BattleRoundEntity() {}

    public BattleRoundEntity(
            UUID id,
            UUID battleId,
            int roundNumber,
            UUID questionVersionId,
            String firstSpeakerSeat,
            String state,
            Instant startedAt,
            Instant completedAt,
            Instant answerDeadline,
            Instant scoreDeadline,
            Instant fairnessDeadline,
            Instant discussionDeadline,
            Instant readinessDeadline) {
        this.id = Objects.requireNonNull(id, "id");
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.roundNumber = roundNumber;
        this.questionVersionId = Objects.requireNonNull(questionVersionId, "questionVersionId");
        this.firstSpeakerSeat = Objects.requireNonNull(firstSpeakerSeat, "firstSpeakerSeat");
        this.state = Objects.requireNonNull(state, "state");
        this.startedAt = startedAt;
        this.completedAt = completedAt;
        this.answerDeadline = answerDeadline;
        this.scoreDeadline = scoreDeadline;
        this.fairnessDeadline = fairnessDeadline;
        this.discussionDeadline = discussionDeadline;
        this.readinessDeadline = readinessDeadline;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBattleId() {
        return battleId;
    }

    public int getRoundNumber() {
        return roundNumber;
    }

    public UUID getQuestionVersionId() {
        return questionVersionId;
    }

    public String getFirstSpeakerSeat() {
        return firstSpeakerSeat;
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

    public Instant getAnswerDeadline() {
        return answerDeadline;
    }

    public Instant getScoreDeadline() {
        return scoreDeadline;
    }

    public Instant getFairnessDeadline() {
        return fairnessDeadline;
    }

    public Instant getDiscussionDeadline() {
        return discussionDeadline;
    }

    public Instant getReadinessDeadline() {
        return readinessDeadline;
    }
}
