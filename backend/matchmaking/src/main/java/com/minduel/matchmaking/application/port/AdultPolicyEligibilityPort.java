package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Adult gate and required policy acceptance for live interaction (KB §11.1 / FR-003).
 */
public interface AdultPolicyEligibilityPort {
    boolean hasAdultAndRequiredPolicies(UUID accountId);
}
