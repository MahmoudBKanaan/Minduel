package com.minduel.assessment.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentItemLocalisationRepository {
    AssessmentItemLocalisation create(AssessmentItemLocalisation localisation);

    Optional<AssessmentItemLocalisation> findByItemAndLanguage(UUID assessmentItemId, String language);

    default List<AssessmentItemLocalisation> findByItemsAndLanguage(
            List<UUID> assessmentItemIds, String language) {
        return assessmentItemIds.stream()
                .map(id -> findByItemAndLanguage(id, language))
                .flatMap(Optional::stream)
                .toList();
    }

    List<AssessmentItemLocalisation> findByItem(UUID assessmentItemId);
}
