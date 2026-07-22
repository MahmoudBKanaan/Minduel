package com.minduel.safety.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.domain.Appeal.Decision;
import com.minduel.safety.domain.Appeal.State;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1375 Appeal")
final class AppealTest {
    private static final Instant T0 = Instant.parse("2026-07-27T16:00:00Z");

    @Test
    void modelsSubmittedThroughOverturned() {
        Appeal submitted = Appeal.submit(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {1, 2, 3},
                T0);
        assertEquals(State.SUBMITTED, submitted.stateEnum());

        Appeal eligibility = submitted.transition(State.ELIGIBILITY_REVIEW);
        Appeal inReview = eligibility.transition(State.IN_REVIEW);
        Appeal overturned = inReview.decide(
                State.OVERTURNED, UUID.randomUUID(), T0.plusSeconds(60), Decision.OVERTURN);

        assertEquals(State.OVERTURNED, overturned.stateEnum());
        assertEquals("OVERTURN", overturned.decision());
        assertTrue(overturned.stateEnum().isTerminal());
    }

    @Test
    void supportsUpholdAndModifiedOutcomes() {
        Appeal base = Appeal.submit(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        new byte[] {9},
                        T0)
                .transition(State.IN_REVIEW);

        Appeal upheld = base.decide(State.UPHELD, UUID.randomUUID(), T0.plusSeconds(10), Decision.UPHOLD);
        assertEquals(State.UPHELD, upheld.stateEnum());

        Appeal modified = Appeal.submit(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        new byte[] {8},
                        T0)
                .transition(State.IN_REVIEW)
                .decide(State.MODIFIED, UUID.randomUUID(), T0.plusSeconds(20), Decision.MODIFY);
        assertEquals(State.MODIFIED, modified.stateEnum());
    }

    @Test
    void rejectsIllegalTransitionsAndMismatchedDecisions() {
        assertTrue(Appeal.isLegalTransition(State.SUBMITTED, State.ELIGIBILITY_REVIEW));
        assertFalse(Appeal.isLegalTransition(State.UPHELD, State.IN_REVIEW));

        Appeal submitted = Appeal.submit(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), new byte[] {1}, T0);
        assertThrows(IllegalArgumentException.class, () -> submitted.transition(State.UPHELD));
        assertThrows(
                IllegalArgumentException.class,
                () -> submitted
                        .transition(State.IN_REVIEW)
                        .decide(State.UPHELD, UUID.randomUUID(), T0.plusSeconds(1), Decision.OVERTURN));
        assertThrows(
                IllegalArgumentException.class,
                () -> new Appeal(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        new byte[] {1},
                        "UNDER_REVIEW",
                        null,
                        T0,
                        null,
                        null));
    }
}
