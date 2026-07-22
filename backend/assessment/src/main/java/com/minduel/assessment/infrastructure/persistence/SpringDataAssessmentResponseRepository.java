package com.minduel.assessment.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use AssessmentResponseRepository. */
interface SpringDataAssessmentResponseRepository extends Repository<AssessmentResponseEntity, UUID> {
    AssessmentResponseEntity saveAndFlush(AssessmentResponseEntity response);

    Optional<AssessmentResponseEntity> findByProgressIdAndItemId(UUID progressId, UUID itemId);

    Optional<AssessmentResponseEntity> findByProgressIdAndClientCommandId(
            UUID progressId, UUID clientCommandId);

    long countByProgressId(UUID progressId);

    List<AssessmentResponseEntity> findByProgressId(UUID progressId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.assessment_response
               SET answer = :answer,
                   client_command_id = :clientCommandId,
                   updated_at = :updatedAt
             WHERE id = :id
               AND progress_id = :progressId
               AND updated_at = :expectedUpdatedAt
            """, nativeQuery = true)
    int reviseIfCurrent(
            @Param("id") UUID id,
            @Param("progressId") UUID progressId,
            @Param("expectedUpdatedAt") Instant expectedUpdatedAt,
            @Param("answer") short answer,
            @Param("clientCommandId") UUID clientCommandId,
            @Param("updatedAt") Instant updatedAt);
}
