package com.minduel.audit.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Internal append-only audit row; never return this entity from an API. Composite identity matches
 * the partitioned primary key (id, occurred_at).
 */
@Entity
@Table(name = "audit_event", schema = "minduel")
@IdClass(AuditEventEntity.AuditEventId.class)
public class AuditEventEntity {
    private static final Set<String> ACTOR_TYPES =
            Set.of("PARTICIPANT", "STAFF", "SYSTEM", "PROCESSOR", "ANONYMOUS");
    private static final Set<String> OUTCOMES = Set.of("SUCCESS", "FAILURE", "DENIED", "PARTIAL");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "actor_type", nullable = false, updatable = false, length = 30)
    private String actorType;

    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(name = "action", nullable = false, updatable = false, length = 100)
    private String action;

    @Column(name = "object_type", nullable = false, updatable = false, length = 80)
    private String objectType;

    @Column(name = "object_id", updatable = false)
    private UUID objectId;

    @Column(name = "purpose", nullable = false, updatable = false, length = 100)
    private String purpose;

    @Column(name = "outcome", nullable = false, updatable = false, length = 30)
    private String outcome;

    @Column(name = "correlation_id", nullable = false, updatable = false)
    private UUID correlationId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", nullable = false, updatable = false, columnDefinition = "jsonb")
    private Map<String, Object> metadata;

    @Id
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected AuditEventEntity() {}

    public AuditEventEntity(
            UUID id,
            String actorType,
            UUID actorId,
            String action,
            String objectType,
            UUID objectId,
            String purpose,
            String outcome,
            UUID correlationId,
            Map<String, Object> metadata,
            Instant occurredAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.actorType = Objects.requireNonNull(actorType, "actorType");
        this.actorId = actorId;
        this.action = Objects.requireNonNull(action, "action");
        this.objectType = Objects.requireNonNull(objectType, "objectType");
        this.objectId = objectId;
        this.purpose = Objects.requireNonNull(purpose, "purpose");
        this.outcome = Objects.requireNonNull(outcome, "outcome");
        this.correlationId = Objects.requireNonNull(correlationId, "correlationId");
        this.metadata = Map.copyOf(Objects.requireNonNull(metadata, "metadata"));
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
        if (!ACTOR_TYPES.contains(actorType)) {
            throw new IllegalArgumentException("unsupported actor type");
        }
        if (action.isBlank() || action.length() > 100) {
            throw new IllegalArgumentException("action must contain 1..100 characters");
        }
        if (objectType.isBlank() || objectType.length() > 80) {
            throw new IllegalArgumentException("objectType must contain 1..80 characters");
        }
        if (purpose.isBlank() || purpose.length() > 100) {
            throw new IllegalArgumentException("purpose must contain 1..100 characters");
        }
        if (!OUTCOMES.contains(outcome)) {
            throw new IllegalArgumentException("unsupported outcome");
        }
    }

    public UUID getId() {
        return id;
    }

    public String getActorType() {
        return actorType;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getAction() {
        return action;
    }

    public String getObjectType() {
        return objectType;
    }

    public UUID getObjectId() {
        return objectId;
    }

    public String getPurpose() {
        return purpose;
    }

    public String getOutcome() {
        return outcome;
    }

    public UUID getCorrelationId() {
        return correlationId;
    }

    public Map<String, Object> getMetadata() {
        return new LinkedHashMap<>(metadata);
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    /** Composite identity for the partitioned audit primary key. */
    public static final class AuditEventId implements Serializable {
        private UUID id;
        private Instant occurredAt;

        public AuditEventId() {}

        public AuditEventId(UUID id, Instant occurredAt) {
            this.id = id;
            this.occurredAt = occurredAt;
        }

        @Override
        public boolean equals(Object candidate) {
            if (this == candidate) {
                return true;
            }
            if (!(candidate instanceof AuditEventId other)) {
                return false;
            }
            return Objects.equals(id, other.id) && Objects.equals(occurredAt, other.occurredAt);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, occurredAt);
        }
    }
}
