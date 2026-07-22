package com.minduel.catalogue.application.port;

import java.util.UUID;

/**
 * Battle/round authority check for question exposure (KB BR-015). Exposure may be recorded only after
 * a round that uses the question version has been created for the battle.
 */
public interface RoundExistencePort {
    /**
     * @return true when battle {@code battleId} has a created round that references {@code
     *     questionVersionId}
     */
    boolean isRoundCreatedForQuestion(UUID battleId, UUID questionVersionId);
}
