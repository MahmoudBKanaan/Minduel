package com.minduel.battle.application.port;

import java.util.List;
import java.util.UUID;

/** Generates and persists the ten-question set for a battle (KB §12.4). */
public interface BattleQuestionPreparationPort {
    /**
     * @return exactly ten unique question version ids in serve order
     */
    List<UUID> prepareTenQuestionVersions(
            UUID battleId, UUID competitionVersionId, String language, UUID accountAId, UUID accountBId);
}
