package com.minduel.battle.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BattleRoundRepository {
    BattleRound create(BattleRound round);

    Optional<BattleRound> findByBattleAndRoundNumber(UUID battleId, int roundNumber);

    List<BattleRound> findBattleRounds(UUID battleId);

    boolean transition(
            UUID roundId,
            String expectedState,
            String nextState,
            Instant startedAt,
            Instant completedAt,
            Instant answerDeadline,
            Instant scoreDeadline,
            Instant fairnessDeadline,
            Instant discussionDeadline,
            Instant readinessDeadline);
}
