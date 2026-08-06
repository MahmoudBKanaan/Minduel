package com.minduel.progression.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal immutable integrity action; never return this persistence entity from an API. */
@Entity
@Table(name = "progression_integrity_action", schema = "minduel")
public class ProgressionIntegrityActionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "experience_award_id", nullable = false, updatable = false)
    private UUID experienceAwardId;

    @Column(name = "action", nullable = false, updatable = false, length = 30)
    private String action;

    @Column(name = "reason_code", nullable = false, updatable = false, length = 60)
    private String reasonCode;

    @Column(name = "requested_by", nullable = false, updatable = false)
    private UUID requestedBy;

    @Column(name = "approved_by", updatable = false)
    private UUID approvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ProgressionIntegrityActionEntity() {}

    public ProgressionIntegrityActionEntity(
            UUID id,
            UUID experienceAwardId,
            String action,
            String reasonCode,
            UUID requestedBy,
            UUID approvedBy,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.experienceAwardId = Objects.requireNonNull(experienceAwardId, "experienceAwardId");
        this.action = Objects.requireNonNull(action, "action");
        this.reasonCode = Objects.requireNonNull(reasonCode, "reasonCode");
        this.requestedBy = Objects.requireNonNull(requestedBy, "requestedBy");
        this.approvedBy = approvedBy;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID getId() {
        return id;
    }

    public UUID getExperienceAwardId() {
        return experienceAwardId;
    }

    public String getAction() {
        return action;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public UUID getRequestedBy() {
        return requestedBy;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
