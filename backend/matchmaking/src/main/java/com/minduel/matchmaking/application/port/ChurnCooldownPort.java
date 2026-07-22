package com.minduel.matchmaking.application.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Join/cancel churn cooldown (KB queue spam / join-cancel velocity). Does not expose internal
 * threshold magnitudes to callers beyond the absolute cooldown end instant.
 */
public interface ChurnCooldownPort {
    /** Applies or refreshes cooldown after a cancel; returns cooldown end instant. */
    Instant applyCancelCooldown(UUID accountId, Instant now);

    Optional<Instant> cooldownUntil(UUID accountId);
}
