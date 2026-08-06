package com.minduel.safety.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal immutable moderation action; never return this entity from an API. */
@Entity
@Table(name = "moderation_action", schema = "minduel")
public class ModerationActionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "case_id", nullable = false, updatable = false)
    private UUID caseId;

    @Column(name = "target_account_id", nullable = false, updatable = false)
    private UUID targetAccountId;

    @Column(name = "action_type", nullable = false, updatable = false, length = 30)
    private String actionType;

    @Column(name = "reason_code", nullable = false, updatable = false, length = 60)
    private String reasonCode;

    @Column(name = "starts_at", nullable = false, updatable = false)
    private Instant startsAt;

    @Column(name = "ends_at", updatable = false)
    private Instant endsAt;

    @Column(name = "actor_id", nullable = false, updatable = false)
    private UUID actorId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ModerationActionEntity() {}

    public ModerationActionEntity(
            UUID id,
            UUID caseId,
            UUID targetAccountId,
            String actionType,
            String reasonCode,
            Instant startsAt,
            Instant endsAt,
            UUID actorId,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.caseId = Objects.requireNonNull(caseId, "caseId");
        this.targetAccountId = Objects.requireNonNull(targetAccountId, "targetAccountId");
        this.actionType = Objects.requireNonNull(actionType, "actionType");
        this.reasonCode = Objects.requireNonNull(reasonCode, "reasonCode");
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt");
        this.endsAt = endsAt;
        this.actorId = Objects.requireNonNull(actorId, "actorId");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID getId() {
        return id;
    }

    public UUID getCaseId() {
        return caseId;
    }

    public UUID getTargetAccountId() {
        return targetAccountId;
    }

    public String getActionType() {
        return actionType;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public UUID getActorId() {
        return actorId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
