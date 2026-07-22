package com.minduel.notification.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use NotificationPreferenceRepository. */
interface SpringDataNotificationPreferenceRepository
        extends Repository<NotificationPreferenceEntity, UUID> {
    NotificationPreferenceEntity saveAndFlush(NotificationPreferenceEntity preference);

    Optional<NotificationPreferenceEntity> findById(UUID accountId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.notification_preference
               SET match_enabled = :matchEnabled,
                   security_enabled = :securityEnabled,
                   moderation_enabled = :moderationEnabled,
                   operations_enabled = :operationsEnabled,
                   marketing_enabled = :marketingEnabled,
                   version = version + 1
             WHERE account_id = :accountId
               AND version = :expectedVersion
               AND :securityEnabled = true
            """, nativeQuery = true)
    int updateIfCurrent(
            @Param("accountId") UUID accountId,
            @Param("expectedVersion") long expectedVersion,
            @Param("matchEnabled") boolean matchEnabled,
            @Param("securityEnabled") boolean securityEnabled,
            @Param("moderationEnabled") boolean moderationEnabled,
            @Param("operationsEnabled") boolean operationsEnabled,
            @Param("marketingEnabled") boolean marketingEnabled);
}
