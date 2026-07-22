package com.minduel.matchmaking.application.port;

import java.util.Optional;
import java.util.UUID;

/** Authenticates that the actor holds an active session suitable for queue heartbeat. */
public interface SessionValidationPort {
    /**
     * @return active session id for the account when authenticated and session is active; empty
     *     otherwise
     */
    Optional<UUID> activeSessionId(UUID accountId);
}
