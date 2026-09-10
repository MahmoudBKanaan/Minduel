package com.minduel.notification.infrastructure.persistence;

import com.minduel.notification.domain.NotificationDelivery;
import com.minduel.notification.domain.NotificationDeliveryRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class NotificationDeliveryRepositoryAdapter implements NotificationDeliveryRepository {
    private final SpringDataNotificationDeliveryRepository deliveries;

    NotificationDeliveryRepositoryAdapter(SpringDataNotificationDeliveryRepository deliveries) {
        this.deliveries = deliveries;
    }

    @Override
    @Transactional
    public NotificationDelivery record(NotificationDelivery delivery) {
        return toDomain(deliveries.saveAndFlush(new NotificationDeliveryEntity(
                delivery.id(),
                delivery.accountId(),
                delivery.eventId(),
                delivery.templateKey(),
                delivery.language(),
                delivery.status(),
                delivery.providerMessageId(),
                delivery.attempts(),
                delivery.createdAt(),
                delivery.deliveredAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<NotificationDelivery> findById(UUID id) {
        return deliveries.findById(id).map(NotificationDeliveryRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<NotificationDelivery> findByEventAndAccount(UUID eventId, UUID accountId) {
        return deliveries
                .findByEventIdAndAccountId(eventId, accountId)
                .map(NotificationDeliveryRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationDelivery> findAccountDeliveries(UUID accountId) {
        return deliveries.findByAccountIdOrderByCreatedAtDesc(accountId).stream()
                .map(NotificationDeliveryRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificationDelivery> findByStatus(String status) {
        return deliveries.findByStatusOrderByCreatedAtAsc(status).stream()
                .map(NotificationDeliveryRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean transition(
            UUID id,
            String expectedStatus,
            String nextStatus,
            String providerMessageId,
            int attempts,
            Instant deliveredAt) {
        return deliveries.transitionIfCurrent(id, expectedStatus, nextStatus, providerMessageId, attempts, deliveredAt)
                == 1;
    }

    private static NotificationDelivery toDomain(NotificationDeliveryEntity entity) {
        return new NotificationDelivery(
                java.util.Objects.requireNonNull(entity.getId(), "id"),
                entity.getAccountId(),
                entity.getEventId(),
                entity.getTemplateKey(),
                entity.getLanguage(),
                entity.getStatus(),
                entity.getProviderMessageId(),
                entity.getAttempts(),
                entity.getCreatedAt(),
                entity.getDeliveredAt());
    }
}
