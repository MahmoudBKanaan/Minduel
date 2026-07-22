package com.minduel.consent.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AdultEligibilityRepository {
    AdultEligibility establish(AdultEligibility eligibility);

    Optional<AdultEligibility> findByAccountId(UUID accountId);

    boolean isEligibleAt(UUID accountId, Instant at);

    boolean replaceIfNewer(AdultEligibility eligibility);
}
