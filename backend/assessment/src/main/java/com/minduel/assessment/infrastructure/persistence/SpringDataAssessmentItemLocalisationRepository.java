package com.minduel.assessment.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal storage mechanism; domain callers use AssessmentItemLocalisationRepository. */
interface SpringDataAssessmentItemLocalisationRepository extends Repository<AssessmentItemLocalisationEntity, UUID> {
    AssessmentItemLocalisationEntity saveAndFlush(AssessmentItemLocalisationEntity localisation);

    Optional<AssessmentItemLocalisationEntity> findByAssessmentItemIdAndLanguage(
            UUID assessmentItemId, String language);

    List<AssessmentItemLocalisationEntity> findByAssessmentItemIdInAndLanguage(
            List<UUID> assessmentItemIds, String language);

    List<AssessmentItemLocalisationEntity> findByAssessmentItemIdOrderByLanguageAsc(UUID assessmentItemId);
}
