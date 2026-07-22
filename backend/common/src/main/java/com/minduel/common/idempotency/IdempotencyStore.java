package com.minduel.common.idempotency;

import java.util.Optional;

/** Persistence port for idempotent command results (Redis hash family + optional durable mirror). */
public interface IdempotencyStore {

    /**
     * Attempts to reserve the idempotency key for {@code requestHash}.
     *
     * @return empty if reserved by this caller; existing record if the key is already complete or
     *     in-flight with the same hash; conflict marker when the same key is used with a different
     *     request hash
     */
    ReserveResult tryReserve(String storageKey, String requestHash);

    /** Persists a completed safe response for a previously reserved key. */
    void complete(String storageKey, String requestHash, int responseCode, String responsePayloadReference);

    /**
     * Rolls back an incomplete reservation so the same key may be retried (e.g. after action
     * failure). No-op if the key is already complete.
     */
    void release(String storageKey, String requestHash);

    /**
     * Expires / deletes the idempotency key (TTL elapsed). Subsequent calls may reserve again.
     */
    void expire(String storageKey);

    Optional<IdempotentRecord> find(String storageKey);

    enum ReserveStatus {
        RESERVED,
        REPLAY,
        IN_PROGRESS,
        CONFLICT
    }

    record ReserveResult(ReserveStatus status, IdempotentRecord existing) {
        public static ReserveResult reserved() {
            return new ReserveResult(ReserveStatus.RESERVED, null);
        }

        public static ReserveResult replay(IdempotentRecord record) {
            return new ReserveResult(ReserveStatus.REPLAY, record);
        }

        public static ReserveResult inProgress(IdempotentRecord record) {
            return new ReserveResult(ReserveStatus.IN_PROGRESS, record);
        }

        public static ReserveResult conflict(IdempotentRecord record) {
            return new ReserveResult(ReserveStatus.CONFLICT, record);
        }
    }

    record IdempotentRecord(
            String requestHash, Integer responseCode, String responsePayloadReference, boolean complete) {}
}
