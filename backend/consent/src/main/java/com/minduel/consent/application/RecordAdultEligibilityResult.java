package com.minduel.consent.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Adult eligibility outcome stored for an account (no date of birth). */
public record RecordAdultEligibilityResult(
        UUID accountId,
        boolean eligible,
        String verificationMethod,
        Instant verifiedAt,
        Optional<Instant> expiresAt,
        Optional<String> evidenceReference) {}
