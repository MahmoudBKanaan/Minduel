package com.minduel.profile.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ProfileSetting(
        UUID id,
        UUID accountId,
        String fieldName,
        boolean visible,
        boolean matchingEnabled,
        Instant updatedAt) {
    public ProfileSetting {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        fieldName = Objects.requireNonNull(fieldName, "fieldName").trim();
        if (fieldName.isEmpty() || fieldName.length() > 60) {
            throw new IllegalArgumentException("fieldName must contain 1 to 60 characters");
        }
        Objects.requireNonNull(updatedAt, "updatedAt");
    }
}
