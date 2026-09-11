package com.minduel.safety.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal versioned moderation workflow row; never return this entity from an API. */
@Entity
@Table(name = "moderation_case", schema = "minduel")
public class ModerationCaseEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "primary_report_id", nullable = false, updatable = false, unique = true)
    private UUID primaryReportId;

    @Column(name = "assigned_to")
    private UUID assignedTo;

    @Column(name = "state", nullable = false, length = 30)
    private String state;

    @Column(name = "priority", nullable = false, length = 20)
    private String priority;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected ModerationCaseEntity() {}

    public ModerationCaseEntity(
            UUID id,
            UUID primaryReportId,
            UUID assignedTo,
            String state,
            String priority,
            long version,
            Instant openedAt,
            Instant dueAt,
            Instant closedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.primaryReportId = Objects.requireNonNull(primaryReportId, "primaryReportId");
        this.assignedTo = assignedTo;
        this.state = Objects.requireNonNull(state, "state");
        this.priority = Objects.requireNonNull(priority, "priority");
        this.version = version;
        this.openedAt = Objects.requireNonNull(openedAt, "openedAt");
        this.dueAt = Objects.requireNonNull(dueAt, "dueAt");
        this.closedAt = closedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPrimaryReportId() {
        return primaryReportId;
    }

    public UUID getAssignedTo() {
        return assignedTo;
    }

    public String getState() {
        return state;
    }

    public String getPriority() {
        return priority;
    }

    public long getVersion() {
        return version;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
