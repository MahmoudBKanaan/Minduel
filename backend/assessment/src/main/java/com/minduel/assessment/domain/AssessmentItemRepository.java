package com.minduel.assessment.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentItemRepository {
    AssessmentItem create(AssessmentItem item);

    Optional<AssessmentItem> findByVersionAndStableKey(UUID assessmentVersionId, String stableKey);

    List<AssessmentItem> findByVersionOrdered(UUID assessmentVersionId);
}
