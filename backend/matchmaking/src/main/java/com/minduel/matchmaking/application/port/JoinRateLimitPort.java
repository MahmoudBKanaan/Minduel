package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Join velocity / temporary restriction without exposing thresholds (KB FR-054, queue join rate
 * table).
 */
public interface JoinRateLimitPort {
    /** @return true when the join is admitted; false when temporarily restricted */
    boolean tryAcquireJoin(UUID accountId);
}
