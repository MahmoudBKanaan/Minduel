package com.minduel.matchmaking.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface MatchReservationRepository {
    MatchReservation reserve(MatchReservation reservation);

    Optional<MatchReservation> findById(UUID id);

    Optional<MatchReservation> findActiveForAccount(UUID accountId, Instant now);

    boolean recordDecision(
            UUID id, UUID accountId, String decision, long expectedLeaseVersion, Instant decidedAt);

    int expireDue(Instant now);
}
