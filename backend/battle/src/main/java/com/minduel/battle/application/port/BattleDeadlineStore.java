package com.minduel.battle.application.port;

import com.minduel.battle.application.BattleTimeoutKind;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Durable store for battle deadlines (KB §14.2). Schedulers must not rely on in-memory timers alone.
 */
public interface BattleDeadlineStore {
    record DeadlineRecord(
            UUID id,
            UUID battleId,
            BattleTimeoutKind kind,
            int roundNumber,
            Instant fireAt,
            String idempotencyKey,
            boolean cancelled,
            Instant createdAt) {}

    void upsert(DeadlineRecord deadline);

    Optional<DeadlineRecord> findByIdempotencyKey(String idempotencyKey);

    List<DeadlineRecord> findDue(Instant nowInclusive, int limit);

    void cancel(UUID battleId, BattleTimeoutKind kind, int roundNumber);

    void markEnqueued(UUID deadlineId);
}
