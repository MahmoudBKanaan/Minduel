package com.minduel.privacy.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Scoped, time-bounded legal hold with explicit authority and review ownership. */
public record LegalHold(
        UUID id,
        Set<String> scope,
        String authorityRef,
        Instant startsAt,
        Instant expiresAt,
        Instant nextReviewAt,
        UUID createdBy,
        Instant createdAt) {
    private static final Duration MAX_HOLD = Duration.ofDays(366);
    private static final Duration MAX_REVIEW = Duration.ofDays(90);

    public LegalHold {
        Objects.requireNonNull(id, "id");
        scope = Set.copyOf(Objects.requireNonNull(scope, "scope"));
        authorityRef = Objects.requireNonNull(authorityRef, "authorityRef").strip();
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        Objects.requireNonNull(nextReviewAt, "nextReviewAt");
        Objects.requireNonNull(createdBy, "createdBy");
        Objects.requireNonNull(createdAt, "createdAt");
        if (scope.isEmpty()
                || scope.stream()
                        .anyMatch(value -> value == null
                                || value.isBlank()
                                || "*".equals(value.strip())
                                || "GLOBAL".equalsIgnoreCase(value.strip()))) {
            throw new IllegalArgumentException("legal hold requires explicit non-global scope");
        }
        if (authorityRef.isBlank() || authorityRef.length() > 255) {
            throw new IllegalArgumentException("authorityRef is required");
        }
        if (!expiresAt.isAfter(startsAt)
                || Duration.between(startsAt, expiresAt).compareTo(MAX_HOLD) > 0) {
            throw new IllegalArgumentException("legal hold must expire within 366 days");
        }
        if (nextReviewAt.isBefore(startsAt)
                || nextReviewAt.isAfter(expiresAt)
                || Duration.between(startsAt, nextReviewAt).compareTo(MAX_REVIEW) > 0) {
            throw new IllegalArgumentException("legal hold review must occur within 90 days");
        }
    }
}
