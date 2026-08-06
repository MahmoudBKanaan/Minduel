package com.minduel.config;

import com.minduel.identity.domain.AccountStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Shared, authoritative participant principal propagated to every bounded context. */
public record AuthenticatedPrincipal(
        UUID accountId, UUID sessionId, AccountStatus accountStatus, Instant authenticatedAt, Instant tokenExpiresAt) {
    public AuthenticatedPrincipal {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(accountStatus, "accountStatus");
        Objects.requireNonNull(authenticatedAt, "authenticatedAt");
        Objects.requireNonNull(tokenExpiresAt, "tokenExpiresAt");
    }
}
