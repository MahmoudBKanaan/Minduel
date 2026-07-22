package com.minduel.battle.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BattleParticipantRepository {
    BattleParticipant assignSeat(BattleParticipant participant);

    Optional<BattleParticipant> findByBattleAndAccount(UUID battleId, UUID accountId);

    List<BattleParticipant> findBattleParticipants(UUID battleId);

    boolean changeConnection(UUID participantId, boolean expectedConnected, boolean connected);

    boolean markLeft(UUID participantId, boolean expectedConnected, Instant leftAt);
}
