package com.minduel.audit.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditEventRepository {
    /** Appends an immutable audit event. No update or delete path is exposed. */
    AuditEvent append(AuditEvent event);

    Optional<AuditEvent> findById(UUID id, Instant occurredAt);

    List<AuditEvent> findByCorrelationId(UUID correlationId);

    List<AuditEvent> findByObject(String objectType, UUID objectId);

    List<AuditEvent> findByActor(String actorType, UUID actorId);
}
