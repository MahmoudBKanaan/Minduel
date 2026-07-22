package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Account status for live queue entry (KB §11.1). Active only — suspended, banned, pending deletion
 * or inactive accounts are not eligible.
 */
public interface AccountEligibilityPort {
    /** @return true when the account may participate in live queues */
    boolean isActiveEligible(UUID accountId);
}
