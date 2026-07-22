package com.minduel.matchmaking.application.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Single live context (BR-001): at most one queue membership, reservation or active battle.
 */
public interface LiveContextPort {
    enum Kind {
        QUEUE,
        RESERVATION,
        BATTLE
    }

    record LiveContext(Kind kind, UUID relatedId) {}

    Optional<LiveContext> find(UUID accountId);

    /** Claims QUEUE live context for the membership id. Fails if another live context exists. */
    boolean tryClaimQueue(UUID accountId, UUID membershipId);

    /** Clears live context when it is QUEUE for the given membership (idempotent). */
    void clearQueue(UUID accountId, UUID membershipId);

    /** Clears any queue live context for the account (cancel path). */
    void clearIfQueue(UUID accountId);

    /**
     * Claims RESERVATION live context for a match id. Fails if another live context exists unless it
     * is already this reservation.
     */
    boolean tryClaimReservation(UUID accountId, UUID matchId);

    /** Clears live context when it is RESERVATION for the given match id (idempotent). */
    void clearReservation(UUID accountId, UUID matchId);
}
