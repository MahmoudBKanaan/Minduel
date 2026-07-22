package com.minduel.assessment.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Persistence and scheduling surface for raw assessment-response retention jobs. */
public interface RawResponseRetentionPort {
    /**
     * Schedules (or upserts) a purge of raw responses tied to a vector at {@code purgeAt}. Idempotent
     * per vector id.
     */
    void schedulePurge(RawResponsePurgeJob job);

    /** Jobs whose purgeAt is at or before {@code now} and not yet completed. */
    List<RawResponsePurgeJob> findDue(Instant now);

    /** Deletes raw responses for the account/version pair; returns deleted row count. */
    int deleteRawResponses(UUID accountId, UUID assessmentVersionId);

    /** Marks the purge job completed after successful deletion. */
    void markCompleted(UUID vectorId, Instant completedAt);

    record RawResponsePurgeJob(
            UUID vectorId,
            UUID accountId,
            UUID assessmentVersionId,
            Instant vectorCreatedAt,
            Instant purgeAt,
            Instant completedAt) {
        public RawResponsePurgeJob {
            Objects.requireNonNull(vectorId, "vectorId");
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
            Objects.requireNonNull(vectorCreatedAt, "vectorCreatedAt");
            Objects.requireNonNull(purgeAt, "purgeAt");
            if (purgeAt.isBefore(vectorCreatedAt)) {
                throw new IllegalArgumentException("purgeAt must not precede vectorCreatedAt");
            }
        }

        public boolean isCompleted() {
            return completedAt != null;
        }
    }
}
