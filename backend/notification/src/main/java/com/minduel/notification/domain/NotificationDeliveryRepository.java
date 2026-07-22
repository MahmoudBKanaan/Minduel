package com.minduel.notification.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationDeliveryRepository {
    NotificationDelivery record(NotificationDelivery delivery);

    Optional<NotificationDelivery> findById(UUID id);

    Optional<NotificationDelivery> findByEventAndAccount(UUID eventId, UUID accountId);

    List<NotificationDelivery> findAccountDeliveries(UUID accountId);

    List<NotificationDelivery> findByStatus(String status);

    /**
     * Conditionally advances status when the current status matches. Returns true only when one row
     * was updated (optimistic single-writer semantics for delivery progression).
     */
    boolean transition(
            UUID id,
            String expectedStatus,
            String nextStatus,
            String providerMessageId,
            int attempts,
            Instant deliveredAt);
}
