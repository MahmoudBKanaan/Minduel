package com.minduel.identity.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record Device(
        UUID id,
        UUID accountId,
        String displayName,
        String platform,
        String appVersion,
        String riskState,
        Instant createdAt,
        Instant lastSeenAt,
        Optional<Instant> revokedAt) {
    public Device {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        displayName = requireNonBlank(displayName, "displayName");
        platform = requireNonBlank(platform, "platform");
        appVersion = requireNonBlank(appVersion, "appVersion");
        riskState = requireNonBlank(riskState, "riskState");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(lastSeenAt, "lastSeenAt");
        revokedAt = Objects.requireNonNull(revokedAt, "revokedAt");
        if (lastSeenAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("lastSeenAt must not precede createdAt");
        }
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }
}
