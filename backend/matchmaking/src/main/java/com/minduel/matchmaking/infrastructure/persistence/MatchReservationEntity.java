package com.minduel.matchmaking.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal match lease mapping; never return this persistence entity from an API. */
@Entity
@Table(name = "match_reservation", schema = "minduel")
public class MatchReservationEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_a_id", nullable = false, updatable = false)
    private UUID accountAId;

    @Column(name = "account_b_id", nullable = false, updatable = false)
    private UUID accountBId;

    @Column(name = "mode", nullable = false, updatable = false, length = 20)
    private String mode;

    @Column(name = "language", nullable = false, updatable = false, length = 2, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    @Column(name = "competition_version_id", updatable = false)
    private UUID competitionVersionId;

    @Column(name = "algorithm_version", nullable = false, updatable = false, length = 40)
    private String algorithmVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "score_components", nullable = false, updatable = false, columnDefinition = "jsonb")
    private Map<String, Object> scoreComponents;

    @Version
    @Column(name = "lease_version", nullable = false)
    private long leaseVersion;

    @Column(name = "reserved_at", nullable = false, updatable = false)
    private Instant reservedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "state", nullable = false, length = 20)
    private String state;

    @Column(name = "account_a_decision", length = 20)
    private String accountADecision;

    @Column(name = "account_b_decision", length = 20)
    private String accountBDecision;

    protected MatchReservationEntity() {}

    public MatchReservationEntity(
            UUID id,
            UUID accountAId,
            UUID accountBId,
            String mode,
            String language,
            UUID competitionVersionId,
            String algorithmVersion,
            Map<String, Object> scoreComponents,
            long leaseVersion,
            Instant reservedAt,
            Instant expiresAt,
            String state,
            String accountADecision,
            String accountBDecision) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountAId = Objects.requireNonNull(accountAId, "accountAId");
        this.accountBId = Objects.requireNonNull(accountBId, "accountBId");
        this.mode = Objects.requireNonNull(mode, "mode");
        this.language = Objects.requireNonNull(language, "language");
        this.competitionVersionId = competitionVersionId;
        this.algorithmVersion = Objects.requireNonNull(algorithmVersion, "algorithmVersion");
        this.scoreComponents = Map.copyOf(Objects.requireNonNull(scoreComponents, "scoreComponents"));
        this.leaseVersion = leaseVersion;
        this.reservedAt = Objects.requireNonNull(reservedAt, "reservedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.state = Objects.requireNonNull(state, "state");
        this.accountADecision = accountADecision;
        this.accountBDecision = accountBDecision;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountAId() {
        return accountAId;
    }

    public UUID getAccountBId() {
        return accountBId;
    }

    public String getMode() {
        return mode;
    }

    public String getLanguage() {
        return language;
    }

    public UUID getCompetitionVersionId() {
        return competitionVersionId;
    }

    public String getAlgorithmVersion() {
        return algorithmVersion;
    }

    public Map<String, Object> getScoreComponents() {
        return Map.copyOf(scoreComponents);
    }

    public long getLeaseVersion() {
        return leaseVersion;
    }

    public Instant getReservedAt() {
        return reservedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public String getState() {
        return state;
    }

    public String getAccountADecision() {
        return accountADecision;
    }

    public String getAccountBDecision() {
        return accountBDecision;
    }
}
