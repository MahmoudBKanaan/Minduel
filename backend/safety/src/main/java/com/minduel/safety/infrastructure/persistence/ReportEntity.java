package com.minduel.safety.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal report row containing encrypted notes; never return this entity from an API. */
@Entity
@Table(name = "report", schema = "minduel")
public class ReportEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "reporter_account_id", nullable = false, updatable = false)
    private UUID reporterAccountId;

    @Column(name = "target_account_id", nullable = false, updatable = false)
    private UUID targetAccountId;

    @Column(name = "battle_id", updatable = false)
    private UUID battleId;

    @Column(name = "reason_code", nullable = false, updatable = false, length = 60)
    private String reasonCode;

    @Column(name = "note_ciphertext", updatable = false)
    private byte[] noteCiphertext;

    @Column(name = "severity", nullable = false, length = 20)
    private String severity;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReportEntity() {}

    public ReportEntity(
            UUID id,
            UUID reporterAccountId,
            UUID targetAccountId,
            UUID battleId,
            String reasonCode,
            byte[] noteCiphertext,
            String severity,
            String status,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.reporterAccountId = Objects.requireNonNull(reporterAccountId, "reporterAccountId");
        this.targetAccountId = Objects.requireNonNull(targetAccountId, "targetAccountId");
        this.battleId = battleId;
        this.reasonCode = Objects.requireNonNull(reasonCode, "reasonCode");
        this.noteCiphertext = noteCiphertext == null ? null : noteCiphertext.clone();
        this.severity = Objects.requireNonNull(severity, "severity");
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID getId() {
        return id;
    }

    public UUID getReporterAccountId() {
        return reporterAccountId;
    }

    public UUID getTargetAccountId() {
        return targetAccountId;
    }

    public UUID getBattleId() {
        return battleId;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public byte[] getNoteCiphertext() {
        return noteCiphertext == null ? null : noteCiphertext.clone();
    }

    public String getSeverity() {
        return severity;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
