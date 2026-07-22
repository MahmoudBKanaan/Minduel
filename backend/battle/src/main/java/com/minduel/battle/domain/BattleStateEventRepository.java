package com.minduel.battle.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BattleStateEventRepository {
    BattleStateEvent append(BattleStateEvent event);

    Optional<BattleStateEvent> findByBattleAndSequence(UUID battleId, long sequence);

    List<BattleStateEvent> replayAfter(UUID battleId, long sequenceExclusive);

    List<BattleStateEvent> findByCorrelationId(UUID correlationId);
}
