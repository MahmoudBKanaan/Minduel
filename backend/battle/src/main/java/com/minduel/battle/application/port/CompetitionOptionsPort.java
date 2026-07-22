package com.minduel.battle.application.port;

import java.util.List;
import java.util.UUID;

/**
 * Requests competition options for random-mode negotiation (KB FR-017). Exact competition queue
 * battles never call this — competition is already fixed.
 */
public interface CompetitionOptionsPort {
    /**
     * @return up to four competition version ids safe for the pair/language
     */
    List<UUID> requestFourOptions(UUID battleId, UUID accountAId, UUID accountBId, String language);
}
