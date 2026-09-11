package com.minduel.administration.security;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Authenticated administrator resolved only from the server-side admin session store. */
public record AdminPrincipal(
        UUID administratorId,
        UUID sessionId,
        String issuer,
        String subject,
        String displayName,
        Set<String> roles,
        Instant stepUpExpiresAt) {
    public AdminPrincipal {
        roles = Set.copyOf(roles);
    }

    public boolean hasStepUpAt(Instant now) {
        return stepUpExpiresAt != null && stepUpExpiresAt.isAfter(now);
    }
}
