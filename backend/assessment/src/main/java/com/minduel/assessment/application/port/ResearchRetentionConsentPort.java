package com.minduel.assessment.application.port;

import java.util.UUID;

/**
 * Whether the account has approved research retention that may keep raw assessment responses beyond
 * the default 90-day window (KB retention schedule).
 */
public interface ResearchRetentionConsentPort {
    boolean hasApprovedResearchRetention(UUID accountId);
}
