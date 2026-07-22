package com.minduel.battle.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Internal persistence mechanism; domain callers use BattleParticipantRepository. */
interface SpringDataBattleParticipantRepository extends Repository<BattleParticipantEntity, UUID> {
    BattleParticipantEntity saveAndFlush(BattleParticipantEntity participant);

    Optional<BattleParticipantEntity> findByBattleIdAndAccountId(UUID battleId, UUID accountId);

    List<BattleParticipantEntity> findByBattleIdOrderBySeatAsc(UUID battleId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.battle_participant
               SET connected = :connected
             WHERE id = :id
               AND connected = :expectedConnected
               AND left_at IS NULL
            """, nativeQuery = true)
    int changeConnectionIfCurrent(
            @Param("id") UUID id,
            @Param("expectedConnected") boolean expectedConnected,
            @Param("connected") boolean connected);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE minduel.battle_participant
               SET connected = false,
                   left_at = :leftAt
             WHERE id = :id
               AND connected = :expectedConnected
               AND left_at IS NULL
               AND :leftAt >= joined_at
            """, nativeQuery = true)
    int markLeftIfCurrent(
            @Param("id") UUID id,
            @Param("expectedConnected") boolean expectedConnected,
            @Param("leftAt") Instant leftAt);
}
