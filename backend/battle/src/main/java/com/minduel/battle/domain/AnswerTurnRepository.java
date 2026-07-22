package com.minduel.battle.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnswerTurnRepository {
    AnswerTurn create(AnswerTurn turn);

    Optional<AnswerTurn> findByRoundAndOrdinal(UUID battleRoundId, short ordinal);

    List<AnswerTurn> findRoundTurns(UUID battleRoundId);

    boolean transition(
            UUID turnId,
            String expectedState,
            String nextState,
            Instant startedAt,
            Instant completedAt,
            boolean timedOut);
}
