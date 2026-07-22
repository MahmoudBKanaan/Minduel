package com.minduel.battle.application.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Durable (or process-local for tests) command idempotency store keyed by principal + client command
 * id (KB D-017).
 */
public interface BattleCommandIdempotencyPort {
    /**
     * @return prior outcome payload if this client command was already accepted
     */
    Optional<String> findResult(UUID principalAccountId, UUID clientCommandId);

    /** Records an accepted command result for at-least-once safe retries. */
    void putResult(UUID principalAccountId, UUID clientCommandId, String resultToken);
}
