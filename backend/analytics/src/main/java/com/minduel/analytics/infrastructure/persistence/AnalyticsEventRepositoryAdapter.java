package com.minduel.analytics.infrastructure.persistence;

import com.minduel.analytics.domain.AnalyticsEvent;
import com.minduel.analytics.domain.AnalyticsEventRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AnalyticsEventRepositoryAdapter implements AnalyticsEventRepository {
    private final SpringDataAnalyticsEventRepository events;

    AnalyticsEventRepositoryAdapter(SpringDataAnalyticsEventRepository events) {
        this.events = events;
    }

    @Override
    @Transactional
    public AnalyticsEvent append(AnalyticsEvent event) {
        return toDomain(events.saveAndFlush(new AnalyticsEventEntity(
                event.id(),
                event.accountPseudonym(),
                event.eventName(),
                event.schemaVersion(),
                event.payloadJson(),
                event.consentClass(),
                event.occurredAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AnalyticsEvent> findById(UUID id) {
        return events.findById(id).map(AnalyticsEventRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnalyticsEvent> findByEventName(String eventName, Instant occurredFrom) {
        return events.findByEventNameSince(eventName, occurredFrom).stream()
                .map(AnalyticsEventRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnalyticsEvent> findByPseudonym(UUID accountPseudonym, Instant occurredFrom) {
        return events.findByPseudonymSince(accountPseudonym, occurredFrom).stream()
                .map(AnalyticsEventRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnalyticsEvent> findByConsentClass(String consentClass, Instant occurredFrom) {
        return events.findByConsentClassSince(consentClass, occurredFrom).stream()
                .map(AnalyticsEventRepositoryAdapter::toDomain)
                .toList();
    }

    private static AnalyticsEvent toDomain(AnalyticsEventEntity entity) {
        return new AnalyticsEvent(
                entity.getId(),
                entity.getAccountPseudonym(),
                entity.getEventName(),
                entity.getSchemaVersion(),
                entity.getPayloadJson(),
                entity.getConsentClass(),
                entity.getOccurredAt());
    }
}
