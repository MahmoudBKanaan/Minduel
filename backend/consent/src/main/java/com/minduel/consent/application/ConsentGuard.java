package com.minduel.consent.application;

import com.minduel.consent.application.LiveEligibilityPolicy.IneligibilityReason;
import com.minduel.consent.application.LiveEligibilityPolicy.LiveEligibilityResult;
import com.minduel.consent.domain.ConsentDecision;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyType;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Central consent and eligibility gate. Call explicitly (or via {@link RequiresConsent}) from:
 *
 * <ul>
 *   <li>random queue join
 *   <li>competition queue join
 *   <li>media grant issuance
 *   <li>assessment completion
 *   <li>optional analytics emission
 * </ul>
 */
@Component
public class ConsentGuard {
    private final LiveEligibilityPolicy liveEligibility;
    private final ConsentRecordRepository consents;

    public ConsentGuard(LiveEligibilityPolicy liveEligibility, ConsentRecordRepository consents) {
        this.liveEligibility = Objects.requireNonNull(liveEligibility, "liveEligibility");
        this.consents = Objects.requireNonNull(consents, "consents");
    }

    public enum Operation {
        /** Join random matchmaking queue — full live eligibility. */
        RANDOM_QUEUE,
        /** Join competition-specific queue — full live eligibility. */
        COMPETITION_QUEUE,
        /** Issue LiveKit/media grant for an active battle — full live eligibility. */
        MEDIA_GRANT,
        /** Complete assessment / produce affinity vector — live gates except matching-use. */
        ASSESSMENT_COMPLETION,
        /** Emit optional product analytics — OPTIONAL_ANALYTICS must be ACCEPT. */
        OPTIONAL_ANALYTICS
    }

    /** Explicit gate: fails with {@link ObjectForbiddenException} when requirements are not met. */
    public void require(UUID accountId, Operation operation) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(operation, "operation");
        switch (operation) {
            case RANDOM_QUEUE, COMPETITION_QUEUE, MEDIA_GRANT -> requireLiveParticipation(accountId);
            case ASSESSMENT_COMPLETION -> requireAssessmentCompletion(accountId);
            case OPTIONAL_ANALYTICS -> requireOptionalAnalytics(accountId);
        }
    }

    @RequiresConsent(Operation.RANDOM_QUEUE)
    public void requireRandomQueue(UUID accountId) {
        require(accountId, Operation.RANDOM_QUEUE);
    }

    @RequiresConsent(Operation.COMPETITION_QUEUE)
    public void requireCompetitionQueue(UUID accountId) {
        require(accountId, Operation.COMPETITION_QUEUE);
    }

    @RequiresConsent(Operation.MEDIA_GRANT)
    public void requireMediaGrant(UUID accountId) {
        require(accountId, Operation.MEDIA_GRANT);
    }

    @RequiresConsent(Operation.ASSESSMENT_COMPLETION)
    public void requireAssessmentCompletion(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        LiveEligibilityResult result = liveEligibility.evaluate(accountId);
        if (result.eligible()) {
            return;
        }
        // Assessment may complete without matching-use consent; all other live gates still apply.
        if (result.reason().orElse(null) == IneligibilityReason.MATCHING_USE_CONSENT_REQUIRED
                && hasAccepted(accountId, PolicyType.PROFILING)) {
            return;
        }
        throw new ObjectForbiddenException();
    }

    @RequiresConsent(Operation.OPTIONAL_ANALYTICS)
    public void requireOptionalAnalytics(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        if (!hasAccepted(accountId, PolicyType.OPTIONAL_ANALYTICS)) {
            throw new ObjectForbiddenException();
        }
    }

    private void requireLiveParticipation(UUID accountId) {
        if (!liveEligibility.isEligible(accountId)) {
            throw new ObjectForbiddenException();
        }
    }

    private boolean hasAccepted(UUID accountId, PolicyType type) {
        return consents
                .findLatest(accountId, type.name())
                .map(r -> r.consentDecision() == ConsentDecision.ACCEPT)
                .orElse(false);
    }

    /**
     * Documented call-site operations that product flows must invoke (annotation + explicit methods
     * above). Used by contract tests.
     */
    public static Operation[] documentedCallSites() {
        return Operation.values();
    }
}
