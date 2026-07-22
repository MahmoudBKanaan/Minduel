package com.minduel.safety.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PairExclusionRepository {
    PairExclusion record(PairExclusion exclusion);

    Optional<PairExclusion> findById(UUID id);

    Optional<PairExclusion> findActivePair(UUID accountLow, UUID accountHigh);

    List<PairExclusion> findActiveForAccount(UUID accountId, Instant at);

    List<PairExclusion> findSourceCaseExclusions(UUID sourceCaseId);

    /**
     * Conditionally deactivates an active exclusion. Returns true only when the row was active
     * and was updated (optimistic single-writer semantics for deactivation).
     */
    boolean deactivate(UUID id, Instant expectedCreatedAt);
}
