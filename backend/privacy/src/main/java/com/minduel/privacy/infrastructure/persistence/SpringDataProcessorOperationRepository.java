package com.minduel.privacy.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use ProcessorOperationRepository. */
interface SpringDataProcessorOperationRepository extends Repository<ProcessorOperationEntity, UUID> {
    ProcessorOperationEntity saveAndFlush(ProcessorOperationEntity operation);

    Optional<ProcessorOperationEntity> findById(UUID id);

    Optional<ProcessorOperationEntity> findByPrivacyRequestIdAndProcessorKeyAndOperation(
            UUID privacyRequestId, String processorKey, String operation);

    List<ProcessorOperationEntity> findByPrivacyRequestIdOrderByRequestedAtAsc(UUID privacyRequestId);

    List<ProcessorOperationEntity> findByStatusOrderByRequestedAtAsc(String status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.processor_operation
               SET status = :nextStatus,
                   completed_at = CAST(:completedAt AS timestamptz),
                   evidence_ref = :evidenceRef
             WHERE id = :id
               AND status = :expectedStatus
               AND :nextStatus IN ('REQUESTED', 'PROCESSING', 'COMPLETED', 'FAILED')
               AND (
                    (:nextStatus IN ('COMPLETED', 'FAILED')
                        AND CAST(:completedAt AS timestamptz) IS NOT NULL
                        AND CAST(:completedAt AS timestamptz) >= requested_at)
                    OR (:nextStatus IN ('REQUESTED', 'PROCESSING')
                        AND CAST(:completedAt AS timestamptz) IS NULL)
               )
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedStatus") String expectedStatus,
            @Param("nextStatus") String nextStatus,
            @Param("completedAt") Instant completedAt,
            @Param("evidenceRef") String evidenceRef);
}
