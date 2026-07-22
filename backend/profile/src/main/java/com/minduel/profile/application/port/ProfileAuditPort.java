package com.minduel.profile.application.port;

import java.util.Map;
import java.util.UUID;

/** Append-only profile audit events (alias change, block create/remove). */
public interface ProfileAuditPort {
    void record(
            UUID correlationId,
            UUID actorAccountId,
            String action,
            String resourceType,
            String resourceId,
            Map<String, String> attributes);
}
