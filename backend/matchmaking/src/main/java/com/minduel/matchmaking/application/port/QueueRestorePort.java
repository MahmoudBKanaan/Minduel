package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Restores an eligible participant to the queue after match release/expiry (KB §11.6), subject to
 * cooldown policy. Must not bypass hard filters.
 */
public interface QueueRestorePort {
    /**
     * @return true when the account was re-queued
     */
    boolean restoreEligibleAfterRelease(UUID accountId, String reasonCode);
}
