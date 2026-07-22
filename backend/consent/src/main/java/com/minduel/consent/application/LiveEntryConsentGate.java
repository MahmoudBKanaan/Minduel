package com.minduel.consent.application;

import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Mandatory pre-check for live product entry points. Matchmaking queue joins and media grant
 * issuance must call these methods (or {@link ConsentGuard} equivalently) before side effects.
 */
@Component
public class LiveEntryConsentGate {
    private final ConsentGuard consentGuard;

    public LiveEntryConsentGate(ConsentGuard consentGuard) {
        this.consentGuard = Objects.requireNonNull(consentGuard, "consentGuard");
    }

    /** Random matchmaking queue join. */
    @RequiresConsent(ConsentGuard.Operation.RANDOM_QUEUE)
    public void beforeRandomQueueJoin(UUID accountId) {
        consentGuard.requireRandomQueue(accountId);
    }

    /** Competition matchmaking queue join. */
    @RequiresConsent(ConsentGuard.Operation.COMPETITION_QUEUE)
    public void beforeCompetitionQueueJoin(UUID accountId) {
        consentGuard.requireCompetitionQueue(accountId);
    }

    /** Battle media grant issuance. */
    @RequiresConsent(ConsentGuard.Operation.MEDIA_GRANT)
    public void beforeMediaGrant(UUID accountId) {
        consentGuard.requireMediaGrant(accountId);
    }

    /** Assessment completion (affinity vector production). */
    @RequiresConsent(ConsentGuard.Operation.ASSESSMENT_COMPLETION)
    public void beforeAssessmentCompletion(UUID accountId) {
        consentGuard.requireAssessmentCompletion(accountId);
    }

    /** Optional product analytics emission. */
    @RequiresConsent(ConsentGuard.Operation.OPTIONAL_ANALYTICS)
    public void beforeOptionalAnalytics(UUID accountId) {
        consentGuard.requireOptionalAnalytics(accountId);
    }
}
