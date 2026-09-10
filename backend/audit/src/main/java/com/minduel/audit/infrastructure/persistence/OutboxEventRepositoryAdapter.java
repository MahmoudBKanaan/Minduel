package com.minduel.audit.infrastructure.persistence;

import com.minduel.audit.domain.OutboxEvent;
import com.minduel.audit.domain.OutboxEventRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class OutboxEventRepositoryAdapter implements OutboxEventRepository {
    private final SpringDataOutboxEventRepository events;
    private final EntityManager entityManager;

    OutboxEventRepositoryAdapter(SpringDataOutboxEventRepository events, EntityManager entityManager) {
        this.events = events;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public OutboxEvent enqueue(OutboxEvent event) {
        OutboxEventEntity entity = new OutboxEventEntity(
                event.id(),
                event.aggregateType(),
                event.aggregateId(),
                event.eventType(),
                event.payloadJson(),
                event.createdAt(),
                event.availableAt(),
                event.publishedAt(),
                event.attempts(),
                event.lastErrorCode());
        try {
            entityManager.persist(entity);
            entityManager.flush();
        } catch (RuntimeException exception) {
            throw new DataIntegrityViolationException("Outbox event already exists or is invalid", exception);
        }
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OutboxEvent> findById(UUID id) {
        return events.findById(id).map(OutboxEventRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OutboxEvent> findUnpublishedAvailable(Instant at) {
        return events.findUnpublishedAvailable(at).stream()
                .map(OutboxEventRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OutboxEvent> findByAggregate(String aggregateType, UUID aggregateId) {
        return events.findByAggregateTypeAndAggregateIdOrderByCreatedAtDesc(aggregateType, aggregateId).stream()
                .map(OutboxEventRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean markPublished(UUID id, Instant publishedAt) {
        return events.markPublishedIfUnpublished(id, publishedAt) == 1;
    }

    @Override
    @Transactional
    public boolean recordFailure(UUID id, Instant nextAvailableAt, String errorCode) {
        return events.recordFailureIfUnpublished(id, nextAvailableAt, errorCode) == 1;
    }

    private static OutboxEvent toDomain(OutboxEventEntity entity) {
        return new OutboxEvent(
                java.util.Objects.requireNonNull(entity.getId(), "id"),
                entity.getAggregateType(),
                entity.getAggregateId(),
                entity.getEventType(),
                entity.getPayloadJson(),
                entity.getCreatedAt(),
                entity.getAvailableAt(),
                entity.getPublishedAt(),
                entity.getAttempts(),
                entity.getLastErrorCode());
    }
}
