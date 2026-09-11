package com.minduel.matchmaking.domain;

import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;

/**
 * Pure commercial random-matching gate (KB BR-004, assessment-policy release_rule, ticket 2394).
 *
 * <p>Order: production-approved catalogue/vector version first (system-wide), then personal complete
 * eligible vector. Competition queues are out of scope.
 */
public final class CommercialRandomMatchingPolicy {
    private CommercialRandomMatchingPolicy() {}

    /**
     * @param productionApprovedAssessmentAndVector true when a PRODUCTION_APPROVED / ACTIVE
     *     assessment pack and vector algorithm version are published for commercial use
     * @param accountHasCompleteEligibleVector true when the participant has a complete eligible
     *     affinity vector
     */
    public static QueueEligibility evaluateRandomMatching(
            boolean productionApprovedAssessmentAndVector, boolean accountHasCompleteEligibleVector) {
        if (!productionApprovedAssessmentAndVector) {
            return QueueEligibility.denied(DenialReason.ASSESSMENT_NOT_PRODUCTION_APPROVED);
        }
        if (!accountHasCompleteEligibleVector) {
            return QueueEligibility.denied(DenialReason.ASSESSMENT_REQUIRED);
        }
        return QueueEligibility.permit();
    }
}
