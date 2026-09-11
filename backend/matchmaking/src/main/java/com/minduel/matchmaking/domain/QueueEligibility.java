package com.minduel.matchmaking.domain;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Explicit queue join eligibility outcome (KB §11.1 hard filters). Returns allowed/denied with a
 * reason code safe for the requesting client — never reveals another user, block-graph details, or
 * internal anti-abuse thresholds.
 */
public final class QueueEligibility {
    public enum DenialReason {
        /** Account is not authenticated or not an adult-eligible participant. */
        ADULT_OR_POLICY_REQUIRED,
        /** Account is suspended, banned, or pending deletion. */
        ACCOUNT_NOT_ELIGIBLE,
        /** Client protocol is incompatible with this partition tier. */
        PROTOCOL_INCOMPATIBLE,
        /** Random mode requires a complete valid assessment vector. */
        ASSESSMENT_REQUIRED,
        /**
         * Commercial random matching is blocked because no production-approved assessment content
         * pack / vector algorithm version is published (KB assessment-policy release_rule, ticket
         * 2394). Distinct from incomplete personal vectors.
         */
        ASSESSMENT_NOT_PRODUCTION_APPROVED,
        /** Language isolation failure (request vs content/partition). */
        LANGUAGE_MISMATCH,
        /** Competition version missing, inactive, or not joinable. */
        COMPETITION_NOT_JOINABLE,
        /** Microphone permission or availability missing. */
        READINESS_REQUIRED,
        /**
         * Pairing is not available under content boundaries or pair exclusions. Intentionally vague —
         * does not disclose which other account or threshold applied.
         */
        PAIRING_UNAVAILABLE,
        /** User already has a queue membership, reservation, or active battle. */
        LIVE_CONTEXT_CONFLICT,
        /** Temporary restriction / rate limit without exposing thresholds. */
        TEMPORARILY_RESTRICTED,
        /** Generic denial when no more specific public reason applies. */
        NOT_ALLOWED
    }

    private final boolean allowed;
    private final DenialReason reason;

    private QueueEligibility(boolean allowed, DenialReason reason) {
        this.allowed = allowed;
        this.reason = reason;
    }

    public static QueueEligibility permit() {
        return new QueueEligibility(true, null);
    }

    public static QueueEligibility denied(DenialReason reason) {
        Objects.requireNonNull(reason, "reason");
        return new QueueEligibility(false, reason);
    }

    public boolean allowed() {
        return allowed;
    }

    public boolean denied() {
        return !allowed;
    }

    public Optional<DenialReason> reason() {
        return Optional.ofNullable(reason);
    }

    /**
     * Client-safe reason token. Never includes account ids, peer aliases, scores, or numeric
     * anti-abuse thresholds.
     */
    public String publicReasonCode() {
        if (allowed) {
            return "ALLOWED";
        }
        return reason.name();
    }

    /**
     * Human-readable message safe for problem+json. Must not name another participant or leak
     * internal limits.
     */
    public String publicMessage() {
        if (allowed) {
            return "Eligible to join the queue.";
        }
        return switch (reason) {
            case ADULT_OR_POLICY_REQUIRED -> "Complete required eligibility steps before joining a live queue.";
            case ACCOUNT_NOT_ELIGIBLE -> "This account cannot join a live queue right now.";
            case PROTOCOL_INCOMPATIBLE -> "Update the app to a compatible version to join this queue.";
            case ASSESSMENT_REQUIRED -> "Complete the current eight-question assessment section before playing.";
            case ASSESSMENT_NOT_PRODUCTION_APPROVED ->
                "Commercial matching is not available until a production-approved assessment is published.";
            case LANGUAGE_MISMATCH -> "Queue language does not match the selected content language.";
            case COMPETITION_NOT_JOINABLE -> "This competition is not available to join.";
            case READINESS_REQUIRED -> "Microphone permission and availability are required.";
            case PAIRING_UNAVAILABLE -> "Matching is not available under current settings.";
            case LIVE_CONTEXT_CONFLICT -> "Leave your current queue, reservation or battle first.";
            case TEMPORARILY_RESTRICTED -> "Please wait before joining a queue again.";
            case NOT_ALLOWED -> "You are not allowed to join this queue.";
        };
    }

    /** Rejects construction of messages that would leak peer identity or thresholds. */
    public static void assertSafePublicText(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("user id")
                || lower.contains("blocked by")
                || lower.contains("threshold")
                || lower.contains("strike total")
                || lower.matches(".*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}.*")) {
            throw new IllegalArgumentException("eligibility message must not reveal peers or thresholds");
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof QueueEligibility that)) {
            return false;
        }
        return allowed == that.allowed && reason == that.reason;
    }

    @Override
    public int hashCode() {
        return Objects.hash(allowed, reason);
    }

    @Override
    public String toString() {
        return allowed ? "QueueEligibility[ALLOWED]" : "QueueEligibility[" + reason + "]";
    }
}
