package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Assessment / affinity vector readiness for random mode (KB §11.1, BR-004, assessment-policy
 * release_rule). Competition mode does not require assessment completion for queue join.
 *
 * <p>Commercial random matching additionally requires a <strong>production-approved</strong>
 * assessment content pack and vector algorithm version. Candidate / pilot packs must not enable
 * commercial queues.
 */
public interface AssessmentVectorPort {
    /**
     * Account has a complete, non-superseded vector that passes minimum quality checks (BR-004).
     */
    boolean hasCompleteEligibleVector(UUID accountId);

    /** Server-authoritative eight-answer admission, separate from affinity readiness. */
    default boolean hasRequiredGameBatch(UUID accountId) { return hasCompleteEligibleVector(accountId); }

    /** Explicit owner configuration is distinct from independent production approval. */
    default boolean hasOwnerConfiguredAssessment() { return false; }

    /**
     * True only when an ACTIVE / PRODUCTION_APPROVED assessment catalogue (and corresponding vector
     * algorithm version) exists for commercial random matching. Must fail closed when unknown.
     */
    boolean hasProductionApprovedAssessmentAndVectorVersion();
}
