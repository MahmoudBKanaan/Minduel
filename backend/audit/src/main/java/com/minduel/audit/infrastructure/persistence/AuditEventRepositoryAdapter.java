package com.minduel.audit.infrastructure.persistence;

import com.minduel.audit.domain.AuditEvent;
import com.minduel.audit.domain.AuditEventRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AuditEventRepositoryAdapter implements AuditEventRepository {
    private final SpringDataAuditEventRepository events;
    private final EntityManager entityManager;

    AuditEventRepositoryAdapter(SpringDataAuditEventRepository events, EntityManager entityManager) {
        this.events = events;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public AuditEvent append(AuditEvent event) {
        AuditEventEntity entity = new AuditEventEntity(
                event.id(),
                event.actorType(),
                event.actorId(),
                event.action(),
                event.objectType(),
                event.objectId(),
                event.purpose(),
                event.outcome(),
                event.correlationId(),
                event.metadata(),
                event.occurredAt());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (RuntimeException exception) {
            throw new DataIntegrityViolationException("Audit event already exists or is invalid", exception);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AuditEvent> findById(UUID id, Instant occurredAt) {
        return events.findById(new AuditEventEntity.AuditEventId(id, occurredAt))
                .map(AuditEventRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEvent> findByCorrelationId(UUID correlationId) {
        return events.findByCorrelationIdOrderByOccurredAtDesc(correlationId).stream()
                .map(AuditEventRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEvent> findByObject(String objectType, UUID objectId) {
        return events.findByObjectTypeAndObjectIdOrderByOccurredAtDesc(objectType, objectId).stream()
                .map(AuditEventRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEvent> findByActor(String actorType, UUID actorId) {
        return events.findByActorTypeAndActorIdOrderByOccurredAtDesc(actorType, actorId).stream()
                .map(AuditEventRepositoryAdapter::toDomain)
                .toList();
    }

    private static AuditEvent toDomain(AuditEventEntity entity) {
        return new AuditEvent(
                entity.getId(),
                entity.getActorType(),
                entity.getActorId(),
                entity.getAction(),
                entity.getObjectType(),
                entity.getObjectId(),
                entity.getPurpose(),
                entity.getOutcome(),
                entity.getCorrelationId(),
                entity.getMetadata(),
                entity.getOccurredAt());
    }
}
