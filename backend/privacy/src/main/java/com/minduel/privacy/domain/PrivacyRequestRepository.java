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

    List<PrivacyRequest> findDueQueue(String status, Instant dueBefore);

    /**
     * Conditionally advances status when the stored version matches. Returns true only when one row
     * was updated (optimistic single-writer semantics).
     */
    boolean transition(
            UUID id,
            long expectedVersion,
            String expectedStatus,
            String nextStatus,
            Instant completedAt,
            String exportObjectKey,
            Instant expiresAt,
            List<String> retainedScope);
}
