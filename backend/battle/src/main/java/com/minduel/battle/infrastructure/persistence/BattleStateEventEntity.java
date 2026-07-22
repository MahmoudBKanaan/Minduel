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

/** Internal append-only event row; never return this persistence entity from an API. */
@Entity
@Table(name = "battle_state_event", schema = "minduel")
public class BattleStateEventEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "battle_id", nullable = false, updatable = false)
    private UUID battleId;

    @Column(name = "sequence", nullable = false, updatable = false)
    private long sequence;

    @Column(name = "event_type", nullable = false, updatable = false, length = 80)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String payloadJson;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "correlation_id", nullable = false, updatable = false)
    private UUID correlationId;

    protected BattleStateEventEntity() {}

    public BattleStateEventEntity(
            UUID id,
            UUID battleId,
            long sequence,
            String eventType,
            String payloadJson,
            Instant occurredAt,
            UUID correlationId) {
        this.id = Objects.requireNonNull(id, "id");
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.sequence = sequence;
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.payloadJson = Objects.requireNonNull(payloadJson, "payloadJson");
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
        this.correlationId = Objects.requireNonNull(correlationId, "correlationId");
    }

    public UUID getId() {
        return id;
    }

    public UUID getBattleId() {
        return battleId;
    }

    public long getSequence() {
        return sequence;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getCorrelationId() {
        return correlationId;
    }
}
