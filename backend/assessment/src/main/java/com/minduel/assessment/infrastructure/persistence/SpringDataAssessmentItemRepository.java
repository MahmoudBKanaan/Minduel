package com.minduel.assessment.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal storage mechanism; domain callers use AssessmentItemRepository. */
interface SpringDataAssessmentItemRepository extends Repository<AssessmentItemEntity, UUID> {
    AssessmentItemEntity saveAndFlush(AssessmentItemEntity item);

    Optional<AssessmentItemEntity> findByAssessmentVersionIdAndStableKey(
            UUID assessmentVersionId, String stableKey);

    List<AssessmentItemEntity> findByAssessmentVersionIdOrderByOrdinalAsc(UUID assessmentVersionId);
}
