package com.minduel.battle.application;

import java.util.UUID;

public record GetBattleSnapshotQuery(UUID battleId, Long afterSequence) {
    public GetBattleSnapshotQuery {
        if (battleId == null || (afterSequence != null && afterSequence < 0)) {
            throw new IllegalArgumentException("Valid battle and sequence required");
        }
    }
}
