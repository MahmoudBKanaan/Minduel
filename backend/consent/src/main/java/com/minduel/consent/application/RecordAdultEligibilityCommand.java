package com.minduel.consent.application;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Adult-gate recording command. Stores only eligibility outcome, verification method/reference and
 * optional expiry — never date of birth (KB adult-only; DOB requires a later approved ADR).
 */
public record RecordAdultEligibilityCommand(
        boolean eligible,
        String verificationMethod,
        Optional<String> evidenceReference,
        Optional<Instant> expiresAt,
        String idempotencyKey) {

    private static final Set<String> ALLOWED_METHODS = Set.of(
            "PROVIDER_AGE_SIGNAL",
            "SELF_ATTESTATION",
            "THIRD_PARTY_AGE_CHECK",
            "PAYMENT_INSTRUMENT_AGE_GATE",
            "SUPPORT_VERIFIED");

    private static final Pattern PROHIBITED_DOB =
            Pattern.compile("(?i)(date[_\\s-]?of[_\\s-]?birth|\\bdob\\b|birth[_\\s-]?date|birthday|yyyy[-/]mm[-/]dd)");

    public RecordAdultEligibilityCommand {
        verificationMethod = requireAllowedMethod(verificationMethod);
        evidenceReference = Objects.requireNonNullElse(evidenceReference, Optional.<String>empty())
                .map(RecordAdultEligibilityCommand::requireSafeReference);
        expiresAt = Objects.requireNonNullElse(expiresAt, Optional.<Instant>empty());
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }

    private static String requireAllowedMethod(String method) {
        Objects.requireNonNull(method, "verificationMethod");
        String normalised = method.strip().toUpperCase(Locale.ROOT);
        if (!ALLOWED_METHODS.contains(normalised)) {
            throw new IllegalArgumentException("verificationMethod is not an approved adult-gate method");
        }
        rejectIfLooksLikeDob(normalised, "verificationMethod");
        return normalised;
    }

    private static String requireSafeReference(String reference) {
        if (reference == null || reference.isBlank() || reference.length() > 255) {
            throw new IllegalArgumentException("evidenceReference is invalid");
        }
        rejectIfLooksLikeDob(reference, "evidenceReference");
        // Opaque reference only — no structured personal data payloads.
        if (reference.contains("{") || reference.contains("}")) {
            throw new IllegalArgumentException("evidenceReference must be an opaque reference, not a document");
        }
        return reference.strip();
    }

    private static void rejectIfLooksLikeDob(String value, String field) {
        if (PROHIBITED_DOB.matcher(value).find()) {
            throw new IllegalArgumentException(field + " must not contain date of birth material");
        }
    }
}
