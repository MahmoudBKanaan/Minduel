package com.minduel.notification.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use NotificationDeliveryRepository. */
interface SpringDataNotificationDeliveryRepository extends Repository<NotificationDeliveryEntity, UUID> {
    NotificationDeliveryEntity saveAndFlush(NotificationDeliveryEntity delivery);

    Optional<NotificationDeliveryEntity> findById(UUID id);

    Optional<NotificationDeliveryEntity> findByEventIdAndAccountId(UUID eventId, UUID accountId);

    List<NotificationDeliveryEntity> findByAccountIdOrderByCreatedAtDesc(UUID accountId);

    List<NotificationDeliveryEntity> findByStatusOrderByCreatedAtAsc(String status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.notification_delivery
               SET status = :nextStatus,
                   provider_message_id = :providerMessageId,
                   attempts = :attempts,
                   delivered_at = CAST(:deliveredAt AS timestamptz)
             WHERE id = :id
               AND status = :expectedStatus
               AND :nextStatus IN ('PENDING', 'SENT', 'DELIVERED', 'FAILED', 'SKIPPED', 'INVALID_TOKEN')
               AND :attempts >= 0
               AND (
                    (:nextStatus = 'DELIVERED'
                        AND CAST(:deliveredAt AS timestamptz) IS NOT NULL
                        AND CAST(:deliveredAt AS timestamptz) >= created_at)
                    OR (:nextStatus <> 'DELIVERED' AND CAST(:deliveredAt AS timestamptz) IS NULL)
               )
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedStatus") String expectedStatus,
            @Param("nextStatus") String nextStatus,
            @Param("providerMessageId") String providerMessageId,
            @Param("attempts") int attempts,
            @Param("deliveredAt") Instant deliveredAt);
}
