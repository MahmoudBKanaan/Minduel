package com.minduel.profile.application.port;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-side check for active severe pair exclusions (moderation-approved, either ordered account
 * pair). Implemented by the safety module composition root.
 */
public interface SeverePairExclusionPort {
    /**
     * @return true when an active, unexpired severe exclusion exists between the two accounts
     */
    boolean hasActiveSevereExclusion(UUID accountA, UUID accountB, Instant at);
}
