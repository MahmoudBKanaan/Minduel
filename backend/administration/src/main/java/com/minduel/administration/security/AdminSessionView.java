package com.minduel.administration.security;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record AdminSessionView(
        UUID id,
        UUID administratorId,
        String displayName,
        Set<String> roles,
        Instant createdAt,
        Instant lastSeenAt,
        Instant inactivityExpiresAt,
        Instant expiresAt,
        boolean stepUpSatisfied,
        Instant stepUpExpiresAt,
        Instant revokedAt) {
    public AdminSessionView {
        roles = Set.copyOf(roles);
    }
}
