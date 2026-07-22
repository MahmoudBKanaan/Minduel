package com.minduel.matchmaking.application.port;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Server-side queue hygiene (KB post-attack / drift recovery). Clients never poll membership expiry —
 * only the backend job removes stale memberships and orphan QUEUE live-context keys.
 */
public interface QueueCleanupPort {
    /**
     * Memberships whose heartbeat is older than {@code heartbeatBefore} (or membership hash missing
     * while still present in a partition sorted set).
     */
    List<StaleMembership> listStaleMemberships(Instant heartbeatBefore, int limit);

    /**
     * Removes membership hash and partition zset member when still matching {@code membershipId}.
     *
     * @return true when something was removed
     */
    boolean removeStaleMembership(UUID accountId, UUID membershipId);

    /**
     * QUEUE live-context entries whose membership no longer exists (orphans). Never returns
     * RESERVATION or BATTLE contexts.
     */
    List<OrphanQueueLiveContext> listOrphanQueueLiveContexts(int limit);

    /**
     * Clears live context only when it is still {@code QUEUE:membershipId} for the account.
     *
     * @return true when cleared
     */
    boolean clearOrphanQueueLiveContext(UUID accountId, UUID membershipId);

    record StaleMembership(UUID accountId, UUID membershipId, String partitionKey, Instant heartbeatAt) {}

    record OrphanQueueLiveContext(UUID accountId, UUID membershipId) {}
}
