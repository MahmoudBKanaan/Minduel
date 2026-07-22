package com.minduel.assessment.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentItemLocalisationRepository {
    AssessmentItemLocalisation create(AssessmentItemLocalisation localisation);

    Optional<AssessmentItemLocalisation> findByItemAndLanguage(UUID assessmentItemId, String language);

    List<AssessmentItemLocalisation> findByItem(UUID assessmentItemId);
}
