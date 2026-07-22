package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentProgressRepository {
    AssessmentProgress create(AssessmentProgress progress);

    Optional<AssessmentProgress> findActive(UUID accountId, UUID assessmentVersionId);

    boolean advance(
            UUID id,
            UUID accountId,
            long expectedServerRevision,
            long clientRevision,
            int lastOrdinal,
            Instant updatedAt);

    boolean complete(
            UUID id,
            UUID accountId,
            long expectedServerRevision,
            long clientRevision,
            Instant completedAt);
}
