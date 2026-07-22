package com.minduel.safety.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.domain.ModerationCase.Priority;
import com.minduel.safety.domain.ModerationCase.State;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1373 ModerationCase")
final class ModerationCaseTest {
    private static final Instant T0 = Instant.parse("2026-07-27T14:00:00Z");

    @Test
    void modelsOpenThroughClosedWithOptimisticVersion() {
        ModerationCase opened = ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.HIGH, T0, T0.plusSeconds(3600));
        assertEquals(State.OPEN, opened.stateEnum());
        assertEquals(0L, opened.version());
        assertNull(opened.closedAt());

        ModerationCase triaged = opened.transition(0, State.TRIAGED, UUID.randomUUID(), null, T0.plusSeconds(10));
        assertEquals(1L, triaged.version());
        assertEquals(State.TRIAGED, triaged.stateEnum());

        ModerationCase inReview = triaged.transition(1, State.IN_REVIEW, null, null, T0.plusSeconds(20));
        ModerationCase actioned = inReview.transition(2, State.ACTIONED, null, null, T0.plusSeconds(30));
        ModerationCase appealed = actioned.transition(3, State.APPEALED, null, null, T0.plusSeconds(40));
        ModerationCase closed = appealed.transition(4, State.CLOSED, null, null, T0.plusSeconds(50));

        assertEquals(State.CLOSED, closed.stateEnum());
        assertEquals(5L, closed.version());
        assertNotNull(closed.closedAt());
        assertTrue(closed.stateEnum().isTerminal());
    }

    @Test
    void optimisticVersionMismatchIsRejected() {
        ModerationCase opened = ModerationCase.open(
                UUID.randomUUID(), UUID.randomUUID(), Priority.MEDIUM, T0, T0.plusSeconds(60));
        assertThrows(
                IllegalStateException.class,
                () -> opened.transition(1, State.TRIAGED, null, null, T0.plusSeconds(1)));
    }

    @Test
    void rejectsIllegalTransitionsAndInvalidConstruction() {
        assertFalse(ModerationCase.isLegalTransition(State.OPEN, State.ACTIONED));
        assertTrue(ModerationCase.isLegalTransition(State.OPEN, State.TRIAGED));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ModerationCase(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        "INVESTIGATING",
                        "HIGH",
                        0,
                        T0,
                        T0.plusSeconds(1),
                        null));
        assertThrows(
                IllegalArgumentException.class,
                () -> new ModerationCase(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        "CLOSED",
                        "HIGH",
                        0,
                        T0,
                        T0.plusSeconds(1),
                        null));
    }
}
