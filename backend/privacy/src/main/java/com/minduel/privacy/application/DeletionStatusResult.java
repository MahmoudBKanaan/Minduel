package com.minduel.privacy.application;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record DeletionStatusResult(
        UUID requestId, Status status, List<String> retainedScopeSummary, OffsetDateTime completedAt) {
    public DeletionStatusResult {
        retainedScopeSummary = List.copyOf(retainedScopeSummary);
    }

    public enum Status {
        NONE,
        REQUESTED,
        RESTRICTED,
        PROCESSING,
        COMPLETED,
        RECOVERED
    }
}
