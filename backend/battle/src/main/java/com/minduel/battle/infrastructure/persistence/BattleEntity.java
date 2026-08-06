package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal authoritative battle persistence mapping; never return this entity from an API. */
@Entity
@Table(name = "battle", schema = "minduel")
public class BattleEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "match_reservation_id", nullable = false, updatable = false, unique = true)
    private UUID matchReservationId;

    @Column(name = "language", nullable = false, updatable = false, length = 2, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    @Column(name = "competition_version_id", updatable = false)
    private UUID competitionVersionId;

    @Column(name = "state", nullable = false, length = 40)
    private String state;

    @Column(name = "current_round", nullable = false)
    private int currentRound;

    @Column(name = "sequence", nullable = false)
    private long sequence;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "battle_rule_version", nullable = false, length = 40)
    private String battleRuleVersion;

    @Column(name = "scoring_rule_version", nullable = false, length = 40)
    private String scoringRuleVersion;

    @Column(name = "progression_rule_version", nullable = false, length = 40)
    private String progressionRuleVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "termination_reason", length = 100)
    private String terminationReason;

    protected BattleEntity() {}

    public BattleEntity(
            UUID id,
            UUID matchReservationId,
            String language,
            UUID competitionVersionId,
            String state,
            int currentRound,
            long sequence,
            long version,
            String battleRuleVersion,
            String scoringRuleVersion,
            String progressionRuleVersion,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt,
            String terminationReason) {
        this.id = Objects.requireNonNull(id, "id");
        this.matchReservationId = Objects.requireNonNull(matchReservationId, "matchReservationId");
        this.language = Objects.requireNonNull(language, "language");
        this.competitionVersionId = competitionVersionId;
        this.state = Objects.requireNonNull(state, "state");
        this.currentRound = currentRound;
        this.sequence = sequence;
        this.version = version;
        this.battleRuleVersion = Objects.requireNonNull(battleRuleVersion, "battleRuleVersion");
        this.scoringRuleVersion = Objects.requireNonNull(scoringRuleVersion, "scoringRuleVersion");
        this.progressionRuleVersion = Objects.requireNonNull(progressionRuleVersion, "progressionRuleVersion");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.startedAt = startedAt;
        this.completedAt = completedAt;
        this.terminationReason = terminationReason;
    }

    public UUID getId() {
        return id;
    }

    public UUID getMatchReservationId() {
        return matchReservationId;
    }

    public String getLanguage() {
        return language;
    }

    public UUID getCompetitionVersionId() {
        return competitionVersionId;
    }

    public String getState() {
        return state;
    }

    public int getCurrentRound() {
        return currentRound;
    }

    public long getSequence() {
        return sequence;
    }

    public long getVersion() {
        return version;
    }

    public String getBattleRuleVersion() {
        return battleRuleVersion;
    }

    public String getScoringRuleVersion() {
        return scoringRuleVersion;
    }

    public String getProgressionRuleVersion() {
        return progressionRuleVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public String getTerminationReason() {
        return terminationReason;
    }
}
