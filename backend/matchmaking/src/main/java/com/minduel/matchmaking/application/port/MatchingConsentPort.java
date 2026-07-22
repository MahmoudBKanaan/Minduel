package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Explicit matching-use consent required before queue entry (KB assessment / profile matching
 * consent). Distinct from visibility toggles.
 */
public interface MatchingConsentPort {
    boolean hasMatchingConsent(UUID accountId);
}
