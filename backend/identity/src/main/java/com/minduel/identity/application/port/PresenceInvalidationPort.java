package com.minduel.identity.application.port;

import java.util.UUID;

/** Invalidates ephemeral Redis/WebSocket presence when a session ends. */
public interface PresenceInvalidationPort {
    void invalidateSessionPresence(UUID accountId, UUID sessionId);
}
