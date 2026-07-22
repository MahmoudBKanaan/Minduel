package com.minduel.profile.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ContentBoundary(
        UUID id,
        UUID accountId,
        String boundaryCode,
        boolean excluded,
        Instant updatedAt) {
    public ContentBoundary {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        boundaryCode = Objects.requireNonNull(boundaryCode, "boundaryCode").trim();
        if (boundaryCode.isEmpty() || boundaryCode.length() > 60) {
            throw new IllegalArgumentException("boundaryCode must contain 1 to 60 characters");
        }
        Objects.requireNonNull(updatedAt, "updatedAt");
    }
}
