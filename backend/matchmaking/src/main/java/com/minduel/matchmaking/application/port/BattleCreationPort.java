package com.minduel.matchmaking.application.port;

import com.minduel.matchmaking.domain.MatchReservation;
import java.util.UUID;

/** Creates a server-authoritative battle after both participants accept a match lease. */
public interface BattleCreationPort {
    /**
     * @return new battle id
     */
    UUID createBattleFromAcceptedMatch(MatchReservation reservation);
}
