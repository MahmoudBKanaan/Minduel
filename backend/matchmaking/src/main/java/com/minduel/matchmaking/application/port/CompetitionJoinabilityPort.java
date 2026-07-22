package com.minduel.matchmaking.application.port;

import java.util.UUID;

/**
 * Active exact competition version joinability for the requested language (KB §8.3 / §11.1).
 */
public interface CompetitionJoinabilityPort {
    enum Outcome {
        JOINABLE,
        NOT_JOINABLE,
        LANGUAGE_MISMATCH
    }

    Outcome evaluate(UUID competitionVersionId, String language);
}
