package com.minduel.battle.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal persistence mechanism; domain callers use BattleStateEventRepository. */
public interface SpringDataBattleStateEventRepository extends Repository<BattleStateEventEntity, UUID> {
    BattleStateEventEntity saveAndFlush(BattleStateEventEntity event);

    Optional<BattleStateEventEntity> findByBattleIdAndSequence(UUID battleId, long sequence);

    List<BattleStateEventEntity> findByBattleIdAndSequenceGreaterThanOrderBySequenceAsc(
            UUID battleId, long sequenceExclusive);

    List<BattleStateEventEntity> findByCorrelationIdOrderByOccurredAtAsc(UUID correlationId);
}
