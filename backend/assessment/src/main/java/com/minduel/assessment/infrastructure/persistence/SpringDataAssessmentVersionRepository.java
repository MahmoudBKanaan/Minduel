package com.minduel.assessment.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use AssessmentVersionRepository. */
interface SpringDataAssessmentVersionRepository extends Repository<AssessmentVersionEntity, UUID> {
    AssessmentVersionEntity saveAndFlush(AssessmentVersionEntity version);

    Optional<AssessmentVersionEntity> findById(UUID id);

    Optional<AssessmentVersionEntity> findBySemanticVersion(String semanticVersion);

    List<AssessmentVersionEntity> findByLifecycleOrderByPublishedAtDesc(String lifecycle);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.assessment_version
               SET lifecycle = 'ACTIVE',
                   approved_by = :approvedBy,
                   published_at = :publishedAt
             WHERE id = :id
               AND lifecycle = :expectedLifecycle
               AND expected_items = 100
            """, nativeQuery = true)
    int activateIfLifecycle(
            @Param("id") UUID id,
            @Param("expectedLifecycle") String expectedLifecycle,
            @Param("approvedBy") UUID approvedBy,
            @Param("publishedAt") Instant publishedAt);
}
