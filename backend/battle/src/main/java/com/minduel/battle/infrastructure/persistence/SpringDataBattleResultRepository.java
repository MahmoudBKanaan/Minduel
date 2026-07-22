package com.minduel.battle.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal persistence mechanism; domain callers use BattleResultRepository. */
interface SpringDataBattleResultRepository extends Repository<BattleResultEntity, UUID> {
    BattleResultEntity saveAndFlush(BattleResultEntity result);

    Optional<BattleResultEntity> findByBattleId(UUID battleId);

    List<BattleResultEntity> findByWinnerAccountIdOrderByFinalisedAtDesc(UUID winnerAccountId);
}
