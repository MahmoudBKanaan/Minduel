package com.minduel.matchmaking.application.port;

import com.minduel.matchmaking.application.CancelQueueResult;
import java.util.Optional;
import java.util.UUID;

/** Principal-scoped cancel idempotency replay store. */
public interface CancelIdempotencyPort {
    Optional<CancelQueueResult> find(UUID accountId, String idempotencyKey);

    void save(UUID accountId, String idempotencyKey, CancelQueueResult result);
}
