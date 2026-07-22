package com.minduel.notification.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Owned channel preferences; security remains mandatory where legally required. */
public record NotificationPreference(
        UUID accountId,
        boolean matchEnabled,
        boolean securityEnabled,
        boolean moderationEnabled,
        boolean operationsEnabled,
        boolean marketingEnabled,
        long version,
        Instant updatedAt) {
    public NotificationPreference {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(updatedAt, "updatedAt");
        if (!securityEnabled) {
            throw new IllegalArgumentException("security notifications cannot be disabled");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
    }
}
