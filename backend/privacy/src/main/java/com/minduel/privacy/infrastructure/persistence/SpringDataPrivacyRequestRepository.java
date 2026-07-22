package com.minduel.privacy.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use PrivacyRequestRepository. */
interface SpringDataPrivacyRequestRepository extends Repository<PrivacyRequestEntity, UUID> {
    PrivacyRequestEntity saveAndFlush(PrivacyRequestEntity request);

    Optional<PrivacyRequestEntity> findById(UUID id);

    List<PrivacyRequestEntity> findByAccountIdOrderByRequestedAtDesc(UUID accountId);

    @Query(value = """
            SELECT *
              FROM minduel.privacy_request
             WHERE account_id = :accountId
               AND type = 'DELETION'
               AND status IN ('REQUESTED', 'RESTRICTED', 'PROCESSING')
             ORDER BY requested_at DESC
             LIMIT 1
            """, nativeQuery = true)
    Optional<PrivacyRequestEntity> findActiveDeletion(@Param("accountId") UUID accountId);

    List<PrivacyRequestEntity> findByStatusAndDueAtLessThanEqualOrderByDueAtAsc(
            String status, Instant dueBefore);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.privacy_request
               SET status = :nextStatus,
                   completed_at = :completedAt,
                   export_object_key = :exportObjectKey,
                   expires_at = :expiresAt,
                   retained_scope = CAST(:retainedScope AS jsonb),
                   version = version + 1
             WHERE id = :id
               AND version = :expectedVersion
               AND status = :expectedStatus
               AND :nextStatus IN (
                    'REQUESTED', 'RESTRICTED', 'PROCESSING', 'READY',
                    'COMPLETED', 'FAILED', 'EXPIRED', 'RECOVERED'
               )
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedVersion") long expectedVersion,
            @Param("expectedStatus") String expectedStatus,
            @Param("nextStatus") String nextStatus,
            @Param("completedAt") Instant completedAt,
            @Param("exportObjectKey") String exportObjectKey,
            @Param("expiresAt") Instant expiresAt,
            @Param("retainedScope") String retainedScope);
}
