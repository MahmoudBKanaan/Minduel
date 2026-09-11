package com.minduel.privacy.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RequestDeletionResult(
        UUID requestId, Status status, OffsetDateTime effectiveRestrictionAt, OffsetDateTime recoveryWindowEndsAt) {
    public enum Status {
        REQUESTED
    }
}
