package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AffinityVectorRepository {
    AffinityVector create(AffinityVector vector);

    Optional<AffinityVector> findCurrentByAccount(UUID accountId);

    Optional<AffinityVector> findById(UUID id);

    List<AffinityVector> findCurrentMatchingEnabled();

    /**
     * Marks the current (non-superseded) vector as historical. Does not rewrite dimension values or
     * other immutable columns on the prior row.
     */
    boolean supersedeCurrent(UUID id, UUID accountId, Instant supersededAt);

    /**
     * Updates matching-use on the account's current vector only. Independent of profile visibility
     * and of vector row deletion.
     */
    boolean updateMatchingEnabled(UUID accountId, boolean matchingEnabled);
}
