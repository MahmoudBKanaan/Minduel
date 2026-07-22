package com.minduel.matchmaking.application.port;

import com.minduel.matchmaking.domain.MatchReservation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Durable match reservation store (PostgreSQL). Complements Redis atomic lease coordination.
 */
public interface MatchReservationStore {
    MatchReservation save(MatchReservation reservation);

    Optional<MatchReservation> findById(UUID id);

    Optional<MatchReservation> findActiveForAccount(UUID accountId, Instant now);

    /**
     * Records accept/decline once per account for the expected lease version.
     *
     * @return true when the decision was newly recorded
     */
    boolean recordDecision(
            UUID matchId, UUID accountId, String decision, long expectedLeaseVersion, Instant decidedAt);

    MatchReservation markAccepted(UUID matchId, Instant at);

    MatchReservation markReleased(UUID matchId, Instant at);

    MatchReservation markExpired(UUID matchId, Instant at);

    /** RESERVED leases with {@code expiresAt <= now}. */
    List<MatchReservation> findDueForExpiry(Instant now);
}
