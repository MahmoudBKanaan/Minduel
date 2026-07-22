package com.minduel.analytics.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal append-only persistence mechanism; domain callers use AnalyticsEventRepository. */
interface SpringDataAnalyticsEventRepository extends Repository<AnalyticsEventEntity, UUID> {
    AnalyticsEventEntity saveAndFlush(AnalyticsEventEntity event);

    Optional<AnalyticsEventEntity> findById(UUID id);

    @Query(value = """
            SELECT *
              FROM minduel.analytics_event
             WHERE event_name = :eventName
               AND occurred_at >= :occurredFrom
             ORDER BY occurred_at DESC
            """, nativeQuery = true)
    List<AnalyticsEventEntity> findByEventNameSince(
            @Param("eventName") String eventName, @Param("occurredFrom") Instant occurredFrom);

    @Query(value = """
            SELECT *
              FROM minduel.analytics_event
             WHERE account_pseudonym = :accountPseudonym
               AND occurred_at >= :occurredFrom
             ORDER BY occurred_at DESC
            """, nativeQuery = true)
    List<AnalyticsEventEntity> findByPseudonymSince(
            @Param("accountPseudonym") UUID accountPseudonym,
            @Param("occurredFrom") Instant occurredFrom);

    @Query(value = """
            SELECT *
              FROM minduel.analytics_event
             WHERE consent_class = :consentClass
               AND occurred_at >= :occurredFrom
             ORDER BY occurred_at DESC
            """, nativeQuery = true)
    List<AnalyticsEventEntity> findByConsentClassSince(
            @Param("consentClass") String consentClass, @Param("occurredFrom") Instant occurredFrom);
}
