package com.minduel.assessment.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use AssessmentProgressRepository. */
interface SpringDataAssessmentProgressRepository extends Repository<AssessmentProgressEntity, UUID> {
    AssessmentProgressEntity saveAndFlush(AssessmentProgressEntity progress);

    Optional<AssessmentProgressEntity> findByAccountIdAndAssessmentVersionIdAndStatus(
            UUID accountId, UUID assessmentVersionId, String status);

    Optional<AssessmentProgressEntity> findFirstByAccountIdAndAssessmentVersionIdOrderByStartedAtDesc(
            UUID accountId, UUID assessmentVersionId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.assessment_progress
               SET last_ordinal = :lastOrdinal,
                   client_revision = :clientRevision,
                   server_revision = server_revision + 1,
                   updated_at = :updatedAt
             WHERE id = :id
               AND account_id = :accountId
               AND status = 'IN_PROGRESS'
               AND server_revision = :expectedServerRevision
               AND client_revision <= :clientRevision
            """, nativeQuery = true)
    int advanceIfCurrent(
            @Param("id") UUID id,
            @Param("accountId") UUID accountId,
            @Param("expectedServerRevision") long expectedServerRevision,
            @Param("clientRevision") long clientRevision,
            @Param("lastOrdinal") int lastOrdinal,
            @Param("updatedAt") Instant updatedAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.assessment_progress
               SET status = 'COMPLETED',
                   last_ordinal = 128,
                   client_revision = :clientRevision,
                   server_revision = server_revision + 1,
                   updated_at = :completedAt,
                   completed_at = :completedAt
             WHERE id = :id
               AND account_id = :accountId
               AND status = 'IN_PROGRESS'
               AND server_revision = :expectedServerRevision
               AND client_revision <= :clientRevision
            """, nativeQuery = true)
    int completeIfCurrent(
            @Param("id") UUID id,
            @Param("accountId") UUID accountId,
            @Param("expectedServerRevision") long expectedServerRevision,
            @Param("clientRevision") long clientRevision,
            @Param("completedAt") Instant completedAt);
}
