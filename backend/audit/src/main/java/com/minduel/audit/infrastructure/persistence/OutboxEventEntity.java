package com.minduel.audit.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * Internal transactional outbox row with redacted payload_json; never return this entity from an
 * API.
 */
@Entity
@Table(name = "outbox_event", schema = "minduel")
public class OutboxEventEntity implements Persistable<UUID> {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "aggregate_type", nullable = false, updatable = false, length = 80)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, updatable = false, length = 100)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private Map<String, Object> payloadJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "available_at", nullable = false)
    private Instant availableAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "last_error_code", length = 80)
    private String lastErrorCode;

    protected OutboxEventEntity() {}

    public OutboxEventEntity(
            UUID id,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            Map<String, Object> payloadJson,
            Instant createdAt,
            Instant availableAt,
            Instant publishedAt,
            int attempts,
            String lastErrorCode) {
        this.id = Objects.requireNonNull(id, "id");
        this.aggregateType = Objects.requireNonNull(aggregateType, "aggregateType");
        this.aggregateId = Objects.requireNonNull(aggregateId, "aggregateId");
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.payloadJson = Map.copyOf(Objects.requireNonNull(payloadJson, "payloadJson"));
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.availableAt = Objects.requireNonNull(availableAt, "availableAt");
        this.publishedAt = publishedAt;
        this.attempts = attempts;
        this.lastErrorCode = lastErrorCode;
        if (aggregateType.isBlank() || aggregateType.length() > 80) {
            throw new IllegalArgumentException("aggregateType must contain 1..80 characters");
        }
        if (eventType.isBlank() || eventType.length() > 100) {
            throw new IllegalArgumentException("eventType must contain 1..100 characters");
        }
        if (availableAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("availableAt cannot precede createdAt");
        }
        if (publishedAt != null && publishedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("publishedAt cannot precede createdAt");
        }
        if (attempts < 0) {
            throw new IllegalArgumentException("attempts must be nonnegative");
        }
        if (lastErrorCode != null && (lastErrorCode.isBlank() || lastErrorCode.length() > 80)) {
            throw new IllegalArgumentException("lastErrorCode must contain 1..80 characters");
        }
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return true;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public UUID getAggregateId() {
        return aggregateId;
    }

    public String getEventType() {
        return eventType;
    }

    public Map<String, Object> getPayloadJson() {
        return new LinkedHashMap<>(payloadJson);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAvailableAt() {
        return availableAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getLastErrorCode() {
        return lastErrorCode;
    }
}
