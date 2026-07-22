package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentResponseRepository {
    AssessmentResponse create(AssessmentResponse response);

    Optional<AssessmentResponse> findByProgressAndItem(UUID progressId, UUID itemId);

    Optional<AssessmentResponse> findByProgressAndClientCommand(UUID progressId, UUID clientCommandId);

    int countByProgress(UUID progressId);

    List<AssessmentResponse> findByProgress(UUID progressId);

    boolean revise(
            UUID id,
            UUID progressId,
            Instant expectedUpdatedAt,
            short answer,
            UUID clientCommandId,
            Instant updatedAt);
}
