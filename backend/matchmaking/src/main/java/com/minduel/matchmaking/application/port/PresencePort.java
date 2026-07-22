package com.minduel.matchmaking.application.port;

import java.time.Instant;
import java.util.UUID;

/** Short-lived presence hash TTL (renewed by heartbeat). */
public interface PresencePort {
    /**
     * Refreshes presence TTL only for an authenticated active session.
     *
     * @return true when presence was refreshed
     */
    boolean refreshPresence(UUID accountId, UUID sessionId, Instant now);
}
