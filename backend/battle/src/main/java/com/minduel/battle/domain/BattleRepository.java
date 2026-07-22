package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface BattleRepository {
    Battle create(Battle battle);

    Optional<Battle> findById(UUID id);

    Optional<Battle> findByMatchReservation(UUID matchReservationId);

    boolean transition(
            UUID id,
            long expectedVersion,
            long expectedSequence,
            String expectedState,
            String nextState,
            int currentRound,
            long nextSequence,
            Instant startedAt,
            Instant completedAt,
            String terminationReason);
}
