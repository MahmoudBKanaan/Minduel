package com.minduel.audit.infrastructure.persistence;

import com.minduel.audit.domain.OutboxEvent;
import com.minduel.audit.domain.OutboxEventRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class OutboxEventRepositoryAdapter implements OutboxEventRepository {
    private final SpringDataOutboxEventRepository events;

    OutboxEventRepositoryAdapter(SpringDataOutboxEventRepository events) {
        this.events = events;
    }

    @Override
    @Transactional
    public OutboxEvent enqueue(OutboxEvent event) {
        return toDomain(events.saveAndFlush(new OutboxEventEntity(
                event.id(),
                event.aggregateType(),
                event.aggregateId(),
                event.eventType(),
                event.payloadJson(),
                event.createdAt(),
                event.availableAt(),
                event.publishedAt(),
                event.attempts(),
                event.lastErrorCode())));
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
        return events.findByAggregateTypeAndAggregateIdOrderByCreatedAtDesc(aggregateType, aggregateId)
                .stream()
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
                entity.getId(),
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
