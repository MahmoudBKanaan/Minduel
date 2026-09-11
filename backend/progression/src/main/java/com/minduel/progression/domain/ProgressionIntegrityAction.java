package com.minduel.progression.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Immutable, attributable integrity action against an experience award. */
public record ProgressionIntegrityAction(
        UUID id,
        UUID experienceAwardId,
        String action,
        String reasonCode,
        UUID requestedBy,
        UUID approvedBy,
        Instant createdAt) {
    private static final Set<String> ACTIONS = Set.of("HOLD", "RELEASE", "CORRECTION", "REVERSAL");

    public ProgressionIntegrityAction {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(experienceAwardId, "experienceAwardId");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(reasonCode, "reasonCode");
        Objects.requireNonNull(requestedBy, "requestedBy");
        Objects.requireNonNull(createdAt, "createdAt");
        if (!ACTIONS.contains(action)) {
            throw new IllegalArgumentException("unsupported integrity action");
        }
        if (reasonCode.isBlank() || reasonCode.length() > 60) {
            throw new IllegalArgumentException("reasonCode must contain 1..60 characters");
        }
        if (approvedBy != null && requestedBy.equals(approvedBy)) {
            throw new IllegalArgumentException("requester and approver must differ");
        }
        if (action.equals("CORRECTION") && approvedBy == null) {
            throw new IllegalArgumentException("corrections require dual approval");
        }
    }
}
