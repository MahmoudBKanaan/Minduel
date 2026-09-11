package com.minduel.privacy.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeletionTombstoneRepository {
    DeletionTombstone record(DeletionTombstone tombstone);

    Optional<DeletionTombstone> findById(UUID id);

    Optional<DeletionTombstone> findByAccountHash(byte[] accountHash);

    Optional<DeletionTombstone> findBySourceRequestId(UUID sourceRequestId);

    List<DeletionTombstone> findExpiringOnOrBefore(Instant at);

    /** Active tombstones that must be replayed before a restored environment is exposed. */
    List<DeletionTombstone> findActiveAt(Instant at);

    /**
     * Conditionally sets expiry when the tombstone still has no expiry. Returns true only when one
     * row was updated (compare-and-set semantics for immutable-style rows).
     */
    boolean assignExpiry(UUID id, Instant expiresAt);
}
