package com.minduel.common.outbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Durable outbox storage port. Claim implementations must use {@code SELECT ... FOR UPDATE SKIP
 * LOCKED} (or equivalent) so concurrent publishers never process the same row.
 */
public interface OutboxRepository {

    /** Enqueues a new unpublished event. */
    void insert(OutboxEvent event);

    /**
     * Claims up to {@code limit} unpublished rows that are available at {@code now}, locking them
     * with SKIP LOCKED semantics.
     */
    List<ClaimedOutboxRow> claimUnpublished(int limit, Instant now);

    void markPublished(UUID eventId, Instant publishedAt);

    void markRetry(UUID eventId, int attempts, Instant nextAvailableAt, String errorCode);

    void markDeadLetter(UUID eventId, int attempts, String errorCode, Instant deadLetteredAt);

    record ClaimedOutboxRow(OutboxEvent event, int attempts) {
        public ClaimedOutboxRow {
            if (attempts < 0) {
                throw new IllegalArgumentException("attempts must be non-negative");
            }
        }
    }
}
