package com.minduel.battle.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BattleResultRepository {
    BattleResult finalizeResult(BattleResult result);

    Optional<BattleResult> findByBattleId(UUID battleId);

    List<BattleResult> findWonByAccount(UUID winnerAccountId);
}
