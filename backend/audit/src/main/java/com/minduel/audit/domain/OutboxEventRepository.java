package com.minduel.audit.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxEventRepository {
    OutboxEvent enqueue(OutboxEvent event);

    Optional<OutboxEvent> findById(UUID id);

    List<OutboxEvent> findUnpublishedAvailable(Instant at);

    List<OutboxEvent> findByAggregate(String aggregateType, UUID aggregateId);

    /**
     * Conditionally marks an unpublished event as published. Returns true only when one unpublished
     * row was updated (optimistic single-publisher semantics).
     */
    boolean markPublished(UUID id, Instant publishedAt);

    /**
     * Conditionally records a delivery failure for an unpublished event, incrementing attempts and
     * optionally deferring availability. Returns true only when one unpublished row was updated.
     */
    boolean recordFailure(UUID id, Instant nextAvailableAt, String errorCode);
}
