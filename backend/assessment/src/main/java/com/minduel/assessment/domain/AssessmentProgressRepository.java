package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentProgressRepository {
    AssessmentProgress create(AssessmentProgress progress);

    Optional<AssessmentProgress> findActive(UUID accountId, UUID assessmentVersionId);

    default Optional<AssessmentProgress> findLatest(UUID accountId, UUID versionId) {
        return findActive(accountId, versionId);
    }

    /** Serializes first creation, answer revisions and completion for one account. */
    default void lockOwner(UUID accountId) {}

    default int completedGames(AssessmentProgress state) { return 0; }

    boolean advance(
            UUID id,
            UUID accountId,
            long expectedServerRevision,
            long clientRevision,
            int lastOrdinal,
            Instant updatedAt);

    boolean complete(UUID id, UUID accountId, long expectedServerRevision, long clientRevision, Instant completedAt);
}
