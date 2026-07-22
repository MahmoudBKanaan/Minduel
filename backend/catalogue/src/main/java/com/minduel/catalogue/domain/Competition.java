package com.minduel.catalogue.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Stable conceptual identity for versioned competition content. */
public record Competition(UUID id, String stableKey, Instant createdAt, Instant retiredAt) {
    public Competition {
        Objects.requireNonNull(id, "id");
        stableKey = Objects.requireNonNull(stableKey, "stableKey").trim();
        if (stableKey.isEmpty() || stableKey.length() > 100) {
            throw new IllegalArgumentException("stableKey must contain 1 to 100 characters");
        }
        Objects.requireNonNull(createdAt, "createdAt");
        if (retiredAt != null && retiredAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("retiredAt must not precede createdAt");
        }
    }
}
