package com.minduel.privacy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Internal processor privacy-operation tracking row without sensitive payload; never return this
 * entity from an API.
 */
@Entity
@Table(name = "processor_operation", schema = "minduel")
public class ProcessorOperationEntity implements Persistable<UUID> {
    private static final Set<String> OPERATIONS = Set.of("DELETE", "EXPORT", "ANONYMISE", "CONFIRM");
    private static final Set<String> STATUSES = Set.of("REQUESTED", "PROCESSING", "COMPLETED", "FAILED");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "privacy_request_id", nullable = false, updatable = false)
    private UUID privacyRequestId;

    @Column(name = "processor_key", nullable = false, updatable = false, length = 80)
    private String processorKey;

    @Column(name = "operation", nullable = false, updatable = false, length = 30)
    private String operation;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "evidence_ref", length = 255)
    private String evidenceRef;

    protected ProcessorOperationEntity() {}

    public ProcessorOperationEntity(
            UUID id,
            UUID privacyRequestId,
            String processorKey,
            String operation,
            String status,
            Instant requestedAt,
            Instant completedAt,
            String evidenceRef) {
        this.id = Objects.requireNonNull(id, "id");
        this.privacyRequestId = Objects.requireNonNull(privacyRequestId, "privacyRequestId");
        this.processorKey = Objects.requireNonNull(processorKey, "processorKey");
        this.operation = Objects.requireNonNull(operation, "operation");
        this.status = Objects.requireNonNull(status, "status");
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt");
        this.completedAt = completedAt;
        this.evidenceRef = evidenceRef;
        if (processorKey.isBlank() || processorKey.length() > 80) {
            throw new IllegalArgumentException("processorKey must contain 1..80 characters");
        }
        if (!OPERATIONS.contains(operation)) {
            throw new IllegalArgumentException("unsupported processor operation");
        }
        if (!STATUSES.contains(status)) {
            throw new IllegalArgumentException("unsupported processor operation status");
        }
        if (completedAt != null && completedAt.isBefore(requestedAt)) {
            throw new IllegalArgumentException("completedAt cannot precede requestedAt");
        }
        boolean terminal = "COMPLETED".equals(status) || "FAILED".equals(status);
        if (terminal != (completedAt != null)) {
            throw new IllegalArgumentException("completedAt must agree with terminal status");
        }
        if (evidenceRef != null && (evidenceRef.isBlank() || evidenceRef.length() > 255)) {
            throw new IllegalArgumentException("evidenceRef must contain 1..255 characters");
        }
    }

    @Override
    public UUID getId() {
        return id;
    }

    /**
     * Processor operations are created only through {@code record}. Assigned UUIDs must
     * use persist so concurrent duplicate identity is rejected by the primary key
     * instead of being merged as an update of the first writer.
     */
    @Override
    public boolean isNew() {
        return true;
    }

    public UUID getPrivacyRequestId() {
        return privacyRequestId;
    }

    public String getProcessorKey() {
        return processorKey;
    }

    public String getOperation() {
        return operation;
    }

    public String getStatus() {
        return status;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public String getEvidenceRef() {
        return evidenceRef;
    }
}
