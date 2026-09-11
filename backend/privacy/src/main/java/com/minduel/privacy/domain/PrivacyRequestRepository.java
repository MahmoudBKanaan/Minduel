package com.minduel.privacy.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PrivacyRequestRepository {
    PrivacyRequest submit(PrivacyRequest request);

    Optional<PrivacyRequest> findById(UUID id);

    List<PrivacyRequest> findAccountRequests(UUID accountId);

    Optional<PrivacyRequest> findActiveDeletion(UUID accountId);

    List<PrivacyRequest> findDueQueue(String type, String status, Instant dueBefore, int limit);

    /**
     * Conditionally advances status when the stored version matches. Returns true only when one row
     * was updated (optimistic single-writer semantics).
     */
    Optional<PrivacyRequest> transition(
            UUID id,
            long expectedVersion,
            String expectedStatus,
            String nextStatus,
            Instant completedAt,
            String exportObjectKey,
            Instant expiresAt,
            List<String> retainedScope);

    Optional<JobFailure> recordJobFailure(
            UUID id, long expectedVersion, String expectedStatus, Instant failedAt, String errorCode);

    record JobFailure(int attempts, boolean deadLettered, Instant nextAttemptAt) {
        public JobFailure {
            if (attempts < 1) throw new IllegalArgumentException("attempts must be positive");
            if (deadLettered == (nextAttemptAt != null)) {
                throw new IllegalArgumentException("dead-lettered failures cannot have a next attempt");
            }
        }
    }
}
