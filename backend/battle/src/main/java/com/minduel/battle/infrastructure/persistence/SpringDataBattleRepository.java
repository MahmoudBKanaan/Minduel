package com.minduel.battle.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal storage mechanism; domain callers use BattleRepository. */
public interface SpringDataBattleRepository extends Repository<BattleEntity, UUID> {
    BattleEntity saveAndFlush(BattleEntity battle);

    Optional<BattleEntity> findById(UUID id);

    Optional<BattleEntity> findByMatchReservationId(UUID matchReservationId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.battle
               SET state = :nextState,
                   current_round = :currentRound,
                   sequence = :nextSequence,
                   version = version + 1,
                   started_at = COALESCE(started_at, :startedAt),
                   completed_at = :completedAt,
                   termination_reason = :terminationReason
             WHERE id = :id
               AND version = :expectedVersion
               AND sequence = :expectedSequence
               AND state = :expectedState
               AND :nextSequence > sequence
            """, nativeQuery = true)
    int transitionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedVersion") long expectedVersion,
            @Param("expectedSequence") long expectedSequence,
            @Param("expectedState") String expectedState,
            @Param("nextState") String nextState,
            @Param("currentRound") int currentRound,
            @Param("nextSequence") long nextSequence,
            @Param("startedAt") Instant startedAt,
            @Param("completedAt") Instant completedAt,
            @Param("terminationReason") String terminationReason);
}
