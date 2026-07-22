package com.minduel.audit.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal append-only persistence mechanism; domain callers use AuditEventRepository. */
interface SpringDataAuditEventRepository
        extends Repository<AuditEventEntity, AuditEventEntity.AuditEventId> {
    AuditEventEntity saveAndFlush(AuditEventEntity event);

    Optional<AuditEventEntity> findById(AuditEventEntity.AuditEventId id);

    List<AuditEventEntity> findByCorrelationIdOrderByOccurredAtDesc(UUID correlationId);

    List<AuditEventEntity> findByObjectTypeAndObjectIdOrderByOccurredAtDesc(
            String objectType, UUID objectId);

    List<AuditEventEntity> findByActorTypeAndActorIdOrderByOccurredAtDesc(
            String actorType, UUID actorId);
}
