package com.minduel.battle.application.port;

import com.minduel.battle.application.BattleTimeoutKind;
import java.time.Instant;
import java.util.UUID;

/** Enqueues idempotent timeout commands for battle timer processing (KB §14.2 / D-017). */
public interface TimeoutCommandQueue {
    record TimeoutCommand(
            UUID commandId,
            UUID battleId,
            BattleTimeoutKind kind,
            int roundNumber,
            String idempotencyKey,
            Instant dueAt,
            Instant enqueuedAt) {}

    /**
     * @return {@code true} if newly enqueued, {@code false} if the idempotency key was already present
     */
    boolean enqueueIdempotent(TimeoutCommand command);
}
