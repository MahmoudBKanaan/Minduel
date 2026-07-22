package com.minduel.privacy.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Privacy export or deletion request with versioned status transitions. */
public record PrivacyRequest(
        UUID id,
        UUID accountId,
        String type,
        String status,
        Instant requestedAt,
        Instant dueAt,
        Instant completedAt,
        String exportObjectKey,
        Instant expiresAt,
        List<String> retainedScope,
        long version) {
    private static final Set<String> TYPES = Set.of("EXPORT", "DELETION");
    private static final Set<String> STATUSES = Set.of(
            "REQUESTED",
            "RESTRICTED",
            "PROCESSING",
            "READY",
            "COMPLETED",
            "FAILED",
            "EXPIRED",
            "RECOVERED");

    public PrivacyRequest {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(requestedAt, "requestedAt");
        Objects.requireNonNull(dueAt, "dueAt");
        retainedScope = List.copyOf(Objects.requireNonNull(retainedScope, "retainedScope"));
        if (!TYPES.contains(type)) {
            throw new IllegalArgumentException("unsupported privacy request type");
        }
        if (!STATUSES.contains(status)) {
            throw new IllegalArgumentException("unsupported privacy request status");
        }
        if (dueAt.isBefore(requestedAt)) {
            throw new IllegalArgumentException("dueAt cannot precede requestedAt");
        }
        if (completedAt != null && completedAt.isBefore(requestedAt)) {
            throw new IllegalArgumentException("completedAt cannot precede requestedAt");
        }
        if (expiresAt != null && expiresAt.isBefore(requestedAt)) {
            throw new IllegalArgumentException("expiresAt cannot precede requestedAt");
        }
        if (exportObjectKey != null
                && (exportObjectKey.isBlank() || exportObjectKey.length() > 255)) {
            throw new IllegalArgumentException("exportObjectKey must contain 1..255 characters");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
        boolean terminal = Set.of("COMPLETED", "READY", "FAILED", "EXPIRED", "RECOVERED").contains(status);
        if (terminal != (completedAt != null)) {
            throw new IllegalArgumentException("completedAt must agree with terminal status");
        }
    }

    @Override
    public List<String> retainedScope() {
        return new ArrayList<>(retainedScope);
    }
}
