package com.minduel.matchmaking.application.port;

import java.time.Instant;
import java.util.UUID;

/**
 * Publishes match lifecycle events (MATCH_FOUND / MATCH_RELEASED) to participants via outbox /
 * push — payloads must never include vectors or safety internals.
 */
public interface MatchEventPublisher {
    void publishMatchFound(
            UUID matchId,
            UUID accountAId,
            UUID accountBId,
            Instant leaseExpiresAt,
            long leaseVersion);

    void publishMatchReleased(
            UUID matchId, UUID accountAId, UUID accountBId, String reasonCode);
}
