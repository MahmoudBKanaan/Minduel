package com.minduel.battle.application.media;

import java.util.UUID;

/**
 * Account eligibility for media grants (KB §24). Banned, blocked-from-service and deleted accounts
 * must not receive grants.
 */
public interface MediaAccountEligibilityPort {
    boolean isEligibleForMedia(UUID accountId);

    /** Default: all accounts eligible (tests / local without identity integration). */
    static MediaAccountEligibilityPort allowAll() {
        return accountId -> true;
    }
}
