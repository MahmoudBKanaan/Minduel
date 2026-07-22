package com.minduel.privacy.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Processor-side privacy operation without sensitive payload content. */
public record ProcessorOperation(
        UUID id,
        UUID privacyRequestId,
        String processorKey,
        String operation,
        String status,
        Instant requestedAt,
        Instant completedAt,
        String evidenceRef) {
    private static final Set<String> OPERATIONS = Set.of("DELETE", "EXPORT", "ANONYMISE", "CONFIRM");
    private static final Set<String> STATUSES = Set.of("REQUESTED", "PROCESSING", "COMPLETED", "FAILED");

    public ProcessorOperation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(privacyRequestId, "privacyRequestId");
        Objects.requireNonNull(processorKey, "processorKey");
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(requestedAt, "requestedAt");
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
}
