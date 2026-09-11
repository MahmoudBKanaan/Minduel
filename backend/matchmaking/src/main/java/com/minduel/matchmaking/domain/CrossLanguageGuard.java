package com.minduel.matchmaking.domain;

import com.minduel.common.language.LanguageIsolation;
import java.util.Objects;
import java.util.UUID;

/**
 * Matchmaking-facing facade for language isolation (ticket 2327).
 * Queue, competition and pair languages must not mix.
 */
public final class CrossLanguageGuard {
    private CrossLanguageGuard() {}

    public static void assertJoinRandom(String actorLanguage, QueuePartition partition) {
        Objects.requireNonNull(partition, "partition");
        LanguageIsolation.assertQueueLanguage(actorLanguage, partition.language(), null);
    }

    public static void assertJoinCompetition(
            String actorLanguage, QueuePartition partition, String competitionLanguage) {
        Objects.requireNonNull(partition, "partition");
        LanguageIsolation.assertQueueLanguage(actorLanguage, partition.language(), competitionLanguage);
    }

    public static void assertPairSameLanguage(String languageA, String languageB) {
        LanguageIsolation.requireSame(languageA, languageB, "match-pair");
    }

    public static void assertReservationMatchesBattle(String reservationLanguage, String battleLanguage) {
        LanguageIsolation.assertBattleLanguage(reservationLanguage, battleLanguage);
    }

    public static void assertRecommendationOption(String pairLanguage, String optionLanguage, UUID optionId) {
        Objects.requireNonNull(optionId, "optionId");
        LanguageIsolation.assertRecommendationLanguage(pairLanguage, optionLanguage);
    }
}
