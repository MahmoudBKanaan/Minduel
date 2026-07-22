package com.minduel.battle.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class RoundStateTest {

    @Test
    void definesFullRoundProtocolStates() {
        Set<RoundState> expected = EnumSet.of(
                RoundState.QUESTION_PRESENTED,
                RoundState.FIRST_ANSWER,
                RoundState.FIRST_SCORE,
                RoundState.SECOND_ANSWER,
                RoundState.SECOND_SCORE,
                RoundState.SCORES_LOCKED,
                RoundState.SCORES_REVEALED,
                RoundState.FAIRNESS,
                RoundState.DISCUSSION,
                RoundState.READINESS,
                RoundState.COMPLETED);
        assertEquals(expected, EnumSet.allOf(RoundState.class));
        assertEquals(11, RoundState.values().length);
    }

    @Test
    void linearHappyPath() {
        assertTrue(RoundState.QUESTION_PRESENTED.canTransitionTo(RoundState.FIRST_ANSWER));
        assertTrue(RoundState.FIRST_ANSWER.canTransitionTo(RoundState.FIRST_SCORE));
        assertTrue(RoundState.FIRST_SCORE.canTransitionTo(RoundState.SECOND_ANSWER));
        assertTrue(RoundState.SECOND_ANSWER.canTransitionTo(RoundState.SECOND_SCORE));
        assertTrue(RoundState.SECOND_SCORE.canTransitionTo(RoundState.SCORES_LOCKED));
        assertTrue(RoundState.SCORES_LOCKED.canTransitionTo(RoundState.SCORES_REVEALED));
        assertTrue(RoundState.SCORES_REVEALED.canTransitionTo(RoundState.FAIRNESS));
        assertTrue(RoundState.FAIRNESS.canTransitionTo(RoundState.DISCUSSION));
        assertTrue(RoundState.DISCUSSION.canTransitionTo(RoundState.READINESS));
        assertTrue(RoundState.READINESS.canTransitionTo(RoundState.COMPLETED));
    }

    @Test
    void rejectsSkipsAndReverseTransitions() {
        assertFalse(RoundState.QUESTION_PRESENTED.canTransitionTo(RoundState.SECOND_ANSWER));
        assertFalse(RoundState.SCORES_REVEALED.canTransitionTo(RoundState.FIRST_SCORE));
        assertFalse(RoundState.COMPLETED.canTransitionTo(RoundState.DISCUSSION));
    }

    @Test
    void answeringAndScoringHelpers() {
        assertTrue(RoundState.FIRST_ANSWER.isAnswering());
        assertTrue(RoundState.SECOND_ANSWER.isAnswering());
        assertFalse(RoundState.DISCUSSION.isAnswering());
        assertTrue(RoundState.FIRST_SCORE.isScoring());
        assertTrue(RoundState.SCORES_LOCKED.scoresConcealed());
        assertFalse(RoundState.SCORES_REVEALED.scoresConcealed());
    }

    @Test
    void parseRoundState() {
        assertEquals(RoundState.SCORES_LOCKED, RoundState.parse("scores_locked"));
        assertThrows(IllegalArgumentException.class, () -> RoundState.parse("PENDING"));
    }
}
