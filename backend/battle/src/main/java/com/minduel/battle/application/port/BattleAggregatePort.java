package com.minduel.battle.application.port;

import com.minduel.battle.domain.BattleAggregate;
import java.util.Optional;
import java.util.UUID;

/** Load/save the authoritative battle aggregate for command handling. */
public interface BattleAggregatePort {
    Optional<BattleAggregate> findById(UUID battleId);

    void save(BattleAggregate aggregate);
}
