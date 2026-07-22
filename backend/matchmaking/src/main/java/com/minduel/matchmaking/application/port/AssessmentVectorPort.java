package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Complete eligible affinity vector for random mode (KB §11.1). Competition mode does not require
 * assessment completion for queue join.
 */
public interface AssessmentVectorPort {
    boolean hasCompleteEligibleVector(UUID accountId);
}
