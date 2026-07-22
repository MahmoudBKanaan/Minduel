package com.minduel.battle.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use AnswerTurnRepository. */
interface SpringDataAnswerTurnRepository extends Repository<AnswerTurnEntity, UUID> {
    AnswerTurnEntity saveAndFlush(AnswerTurnEntity turn);

    Optional<AnswerTurnEntity> findByBattleRoundIdAndOrdinal(UUID battleRoundId, short ordinal);

    List<AnswerTurnEntity> findByBattleRoundIdOrderByOrdinalAsc(UUID battleRoundId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.answer_turn
               SET state = :nextState,
                   started_at = COALESCE(started_at, :startedAt),
                   completed_at = :completedAt,
                   timed_out = :timedOut
             WHERE id = :id
               AND state = :expectedState
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedState") String expectedState,
            @Param("nextState") String nextState,
            @Param("startedAt") Instant startedAt,
            @Param("completedAt") Instant completedAt,
            @Param("timedOut") boolean timedOut);
}
