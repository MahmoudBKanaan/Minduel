package com.minduel.audit.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use OutboxEventRepository. */
interface SpringDataOutboxEventRepository extends Repository<OutboxEventEntity, UUID> {
    OutboxEventEntity saveAndFlush(OutboxEventEntity event);

    Optional<OutboxEventEntity> findById(UUID id);

    @Query(value = """
            SELECT *
              FROM minduel.outbox_event
             WHERE published_at IS NULL
               AND available_at <= :at
             ORDER BY available_at
            """, nativeQuery = true)
    List<OutboxEventEntity> findUnpublishedAvailable(@Param("at") Instant at);

    List<OutboxEventEntity> findByAggregateTypeAndAggregateIdOrderByCreatedAtDesc(
            String aggregateType, UUID aggregateId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.outbox_event
               SET published_at = :publishedAt,
                   last_error_code = NULL
             WHERE id = :id
               AND published_at IS NULL
               AND :publishedAt >= created_at
            """, nativeQuery = true)
    int markPublishedIfUnpublished(
            @Param("id") UUID id, @Param("publishedAt") Instant publishedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.outbox_event
               SET attempts = attempts + 1,
                   available_at = :nextAvailableAt,
                   last_error_code = :errorCode
             WHERE id = :id
               AND published_at IS NULL
               AND :nextAvailableAt >= created_at
               AND :errorCode IS NOT NULL
               AND length(btrim(:errorCode)) BETWEEN 1 AND 80
            """, nativeQuery = true)
    int recordFailureIfUnpublished(
            @Param("id") UUID id,
            @Param("nextAvailableAt") Instant nextAvailableAt,
            @Param("errorCode") String errorCode);
}
