package com.minduel.consent.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record AdultEligibility(
        UUID accountId,
        boolean eligible,
        String method,
        Instant verifiedAt,
        Optional<Instant> expiresAt,
        Optional<String> evidenceReference) {
    public AdultEligibility {
        Objects.requireNonNull(accountId, "accountId");
        method = requireNonBlank(method, "method");
        Objects.requireNonNull(verifiedAt, "verifiedAt");
        expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        evidenceReference = Objects.requireNonNull(evidenceReference, "evidenceReference")
                .map(value -> requireNonBlank(value, "evidenceReference"));
        if (expiresAt.filter(expiry -> !expiry.isAfter(verifiedAt)).isPresent()) {
            throw new IllegalArgumentException("expiresAt must be after verifiedAt");
        }
    }

    public boolean isValidAt(Instant at) {
        Objects.requireNonNull(at, "at");
        return eligible
                && !verifiedAt.isAfter(at)
                && expiresAt.map(at::isBefore).orElse(true);
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }
}
