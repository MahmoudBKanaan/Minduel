package com.minduel.battle.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use BattleRoundRepository. */
interface SpringDataBattleRoundRepository extends Repository<BattleRoundEntity, UUID> {
    BattleRoundEntity saveAndFlush(BattleRoundEntity round);

    Optional<BattleRoundEntity> findByBattleIdAndRoundNumber(UUID battleId, int roundNumber);

    List<BattleRoundEntity> findByBattleIdOrderByRoundNumberAsc(UUID battleId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.battle_round
               SET state = :nextState,
                   started_at = COALESCE(started_at, :startedAt),
                   completed_at = :completedAt,
                   answer_deadline = :answerDeadline,
                   score_deadline = :scoreDeadline,
                   fairness_deadline = :fairnessDeadline,
                   discussion_deadline = :discussionDeadline,
                   readiness_deadline = :readinessDeadline
             WHERE id = :id
               AND state = :expectedState
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedState") String expectedState,
            @Param("nextState") String nextState,
            @Param("startedAt") Instant startedAt,
            @Param("completedAt") Instant completedAt,
            @Param("answerDeadline") Instant answerDeadline,
            @Param("scoreDeadline") Instant scoreDeadline,
            @Param("fairnessDeadline") Instant fairnessDeadline,
            @Param("discussionDeadline") Instant discussionDeadline,
            @Param("readinessDeadline") Instant readinessDeadline);
}
