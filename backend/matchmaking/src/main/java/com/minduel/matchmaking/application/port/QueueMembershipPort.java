package com.minduel.matchmaking.application.port;

import com.minduel.matchmaking.application.QueueMembership;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Ephemeral queue membership store (Redis-backed in production). */
public interface QueueMembershipPort {
    Optional<QueueMembership> findByAccount(UUID accountId);

    Optional<QueueMembership> findByIdempotency(UUID accountId, String idempotencyKey);

    QueueMembership enqueue(
            UUID membershipId,
            UUID accountId,
            QueuePartition partition,
            Instant joinedAt,
            String idempotencyKey,
            UUID sessionId);

    /**
     * Removes membership for the account if present.
     *
     * @return removed membership, or empty when already absent
     */
    Optional<QueueMembership> removeByAccount(UUID accountId);

    /**
     * Refreshes queue membership and sorted-set TTL only when membership id matches.
     *
     * @return true when membership was refreshed
     */
    boolean refreshTtl(UUID accountId, UUID expectedMembershipId, Instant heartbeatAt);
}
