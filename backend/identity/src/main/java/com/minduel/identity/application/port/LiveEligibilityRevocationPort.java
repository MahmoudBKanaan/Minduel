package com.minduel.identity.application.port;

import java.util.UUID;

/**
 * Revokes active queue membership and media-grant eligibility when an account is restricted out of
 * live participation (suspended, banned, deletion-pending, deleted).
 */
public interface LiveEligibilityRevocationPort {
    void revokeQueueAndMediaEligibility(UUID accountId);
}
