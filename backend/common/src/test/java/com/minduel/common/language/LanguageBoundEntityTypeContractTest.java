package com.minduel.common.language;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Ticket 2326 — required language-bound aggregates. */
class LanguageBoundEntityTypeContractTest {

    @Test
    void coversAssessmentCompetitionQuestionQueueMatchBattle() {
        Set<String> names = Arrays.stream(LanguageBoundEntityType.values())
                .map(LanguageBoundEntityType::tableOrAggregate)
                .collect(Collectors.toSet());
        assertTrue(names.contains("assessment_version"));
        assertTrue(names.contains("competition_version"));
        assertTrue(names.contains("question_version"));
        assertTrue(names.contains("queue_partition"));
        assertTrue(names.contains("match_reservation"));
        assertTrue(names.contains("battle"));
    }
}
