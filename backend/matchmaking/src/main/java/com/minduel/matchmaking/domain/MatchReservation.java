package com.minduel.matchmaking.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Canonically ordered, versioned participant-pair reservation lease. */
public record MatchReservation(
        UUID id,
        UUID accountAId,
        UUID accountBId,
        String mode,
        String language,
        UUID competitionVersionId,
        String algorithmVersion,
        Map<String, Object> scoreComponents,
        long leaseVersion,
        Instant reservedAt,
        Instant expiresAt,
        String state,
        String accountADecision,
        String accountBDecision) {
    public MatchReservation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountAId, "accountAId");
        Objects.requireNonNull(accountBId, "accountBId");
        if (accountAId.toString().compareTo(accountBId.toString()) >= 0) {
            throw new IllegalArgumentException("accounts must be distinct and canonically ordered");
        }
        mode = oneOf(mode, "mode", "RANDOM", "COMPETITION");
        language = oneOf(language, "language", "en", "ar");
        algorithmVersion =
                Objects.requireNonNull(algorithmVersion, "algorithmVersion").trim();
        if (algorithmVersion.isEmpty() || algorithmVersion.length() > 40) {
            throw new IllegalArgumentException("algorithmVersion must contain 1 to 40 characters");
        }
        scoreComponents = Map.copyOf(Objects.requireNonNull(scoreComponents, "scoreComponents"));
        if (leaseVersion < 0) {
            throw new IllegalArgumentException("leaseVersion must be nonnegative");
        }
        Objects.requireNonNull(reservedAt, "reservedAt");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(reservedAt)) {
            throw new IllegalArgumentException("expiresAt must follow reservedAt");
        }
        state = oneOf(state, "state", "RESERVED", "ACCEPTED", "RELEASED", "EXPIRED");
        accountADecision = optionalDecision(accountADecision);
        accountBDecision = optionalDecision(accountBDecision);
    }

    private static String optionalDecision(String value) {
        return value == null ? null : oneOf(value, "decision", "ACCEPT", "DECLINE");
    }

    private static String oneOf(String value, String name, String... allowed) {
        String candidate = Objects.requireNonNull(value, name);
        for (String item : allowed) {
            if (candidate.equals(item)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("unsupported " + name);
    }
}
