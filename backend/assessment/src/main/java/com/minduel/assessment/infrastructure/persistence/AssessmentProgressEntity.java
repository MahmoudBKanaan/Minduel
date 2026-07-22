package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal owner-scoped progress state; API responses use dedicated contracts. */
@Entity
@Table(name = "assessment_progress", schema = "minduel")
public class AssessmentProgressEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "assessment_version_id", nullable = false, updatable = false)
    private UUID assessmentVersionId;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "last_ordinal", nullable = false)
    private int lastOrdinal;

    @Column(name = "client_revision", nullable = false)
    private long clientRevision;

    @Column(name = "server_revision", nullable = false)
    private long serverRevision;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected AssessmentProgressEntity() {}

    public AssessmentProgressEntity(
            UUID id,
            UUID accountId,
            UUID assessmentVersionId,
            String status,
            int lastOrdinal,
            long clientRevision,
            long serverRevision,
            Instant startedAt,
            Instant updatedAt,
            Instant completedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.assessmentVersionId = Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        this.status = Objects.requireNonNull(status, "status");
        this.lastOrdinal = lastOrdinal;
        this.clientRevision = clientRevision;
        this.serverRevision = serverRevision;
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.completedAt = completedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getAssessmentVersionId() {
        return assessmentVersionId;
    }

    public String getStatus() {
        return status;
    }

    public int getLastOrdinal() {
        return lastOrdinal;
    }

    public long getClientRevision() {
        return clientRevision;
    }

    public long getServerRevision() {
        return serverRevision;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
