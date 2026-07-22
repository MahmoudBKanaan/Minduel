package com.minduel.matchmaking.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;

final class QueueModeTest {

    @Test
    void definesRandomAndCompetition() {
        assertEquals(EnumSet.of(QueueMode.RANDOM, QueueMode.COMPETITION), EnumSet.allOf(QueueMode.class));
    }

    @Test
    void randomRequiresAssessmentNotCompetitionVersion() {
        assertTrue(QueueMode.RANDOM.requiresCompleteAssessment());
        assertFalse(QueueMode.RANDOM.requiresCompetitionVersion());
    }

    @Test
    void competitionRequiresVersionNotAssessmentGate() {
        assertTrue(QueueMode.COMPETITION.requiresCompetitionVersion());
        assertFalse(QueueMode.COMPETITION.requiresCompleteAssessment());
    }

    @Test
    void parseIsCaseInsensitive() {
        assertEquals(QueueMode.RANDOM, QueueMode.parse("random"));
        assertEquals(QueueMode.COMPETITION, QueueMode.parse(" Competition "));
        assertThrows(IllegalArgumentException.class, () -> QueueMode.parse("AFFINITY"));
        assertThrows(NullPointerException.class, () -> QueueMode.parse(null));
    }
}
