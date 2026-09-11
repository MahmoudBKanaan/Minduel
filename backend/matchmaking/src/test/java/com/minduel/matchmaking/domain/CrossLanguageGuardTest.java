package com.minduel.matchmaking.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.common.error.DomainException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CrossLanguageGuardTest {

    @Test
    void allowsSameLanguageQueueJoin() {
        QueuePartition partition = QueuePartition.random("en", "p1", "r1");
        assertDoesNotThrow(() -> CrossLanguageGuard.assertJoinRandom("en", partition));
        assertDoesNotThrow(
                () -> CrossLanguageGuard.assertJoinCompetition("ar", QueuePartition.random("ar", "p1", "r1"), "ar"));
    }

    @Test
    void rejectsCrossLanguageQueueAndRecommendation() {
        QueuePartition en = QueuePartition.random("en", "p1", "r1");
        assertThrows(DomainException.class, () -> CrossLanguageGuard.assertJoinRandom("ar", en));
        assertThrows(DomainException.class, () -> CrossLanguageGuard.assertJoinCompetition("en", en, "ar"));
        assertThrows(
                DomainException.class,
                () -> CrossLanguageGuard.assertRecommendationOption("en", "ar", UUID.randomUUID()));
        assertThrows(DomainException.class, () -> CrossLanguageGuard.assertPairSameLanguage("en", "ar"));
    }
}
