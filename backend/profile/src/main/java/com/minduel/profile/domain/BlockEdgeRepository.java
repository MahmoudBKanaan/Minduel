package com.minduel.profile.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BlockEdgeRepository {
    BlockEdge create(BlockEdge edge);

    Optional<BlockEdge> findById(UUID edgeId);

    boolean existsActiveBetween(UUID firstAccountId, UUID secondAccountId);

    List<BlockEdge> findActiveBlockedBy(UUID blockerAccountId);

    boolean removeOwnedActive(UUID edgeId, UUID blockerAccountId, Instant removedAt);
}
