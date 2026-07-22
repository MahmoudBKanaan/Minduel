package com.minduel.matchmaking.application;

import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Server-owned queue membership snapshot (ephemeral coordination; not a ranking input). */
public record QueueMembership(
        UUID membershipId,
        UUID accountId,
        QueuePartition partition,
        Instant joinedAt,
        Instant heartbeatAt,
        String idempotencyKey,
        UUID sessionId) {
    public QueueMembership {
        Objects.requireNonNull(membershipId, "membershipId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(partition, "partition");
        Objects.requireNonNull(joinedAt, "joinedAt");
        Objects.requireNonNull(heartbeatAt, "heartbeatAt");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        // sessionId may be null when session is not bound yet (join path may supply later).
    }

    public QueueMembership withHeartbeat(Instant at) {
        return new QueueMembership(
                membershipId, accountId, partition, joinedAt, at, idempotencyKey, sessionId);
    }
}
