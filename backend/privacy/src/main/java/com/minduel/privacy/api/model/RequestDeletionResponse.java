package com.minduel.privacy.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record RequestDeletionResponse(
        UUID requestId, Status status, OffsetDateTime effectiveRestrictionAt, OffsetDateTime recoveryWindowEndsAt) {
    public enum Status {
        REQUESTED
    }
}
