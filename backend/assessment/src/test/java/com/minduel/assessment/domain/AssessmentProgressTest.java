package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class AssessmentProgressTest {
    private static final Instant T0 = Instant.parse("2026-07-25T10:00:00Z");

    @Test
    void modelsInProgressCompletedAndInvalidatedWithServerRevisionAndLastOrdinal() {
        assertEquals(
                EnumSet.of(
                        AssessmentProgressStatus.IN_PROGRESS,
                        AssessmentProgressStatus.COMPLETED,
                        AssessmentProgressStatus.INVALIDATED),
                EnumSet.allOf(AssessmentProgressStatus.class));

        AssessmentProgress progress = AssessmentProgress.start(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        assertEquals(AssessmentProgressStatus.IN_PROGRESS, progress.stage());
        assertEquals(0, progress.lastOrdinal());
        assertEquals(0L, progress.serverRevision());
        assertTrue(progress.acceptsResponses());

        AssessmentProgress advanced = progress.advance(0L, 1L, 40, T0.plusSeconds(10));
        assertEquals(40, advanced.lastOrdinal());
        assertEquals(1L, advanced.serverRevision());
        assertEquals(1L, advanced.clientRevision());

        AssessmentProgress almostDone = advanced.advance(1L, 2L, 100, T0.plusSeconds(20));
        AssessmentProgress completed = almostDone.complete(2L, 3L, T0.plusSeconds(30));
        assertEquals(AssessmentProgressStatus.COMPLETED, completed.stage());
        assertEquals(100, completed.lastOrdinal());
        assertEquals(3L, completed.serverRevision());
        assertFalse(completed.acceptsResponses());
        assertEquals(T0.plusSeconds(30), completed.completedAt());
    }

    @Test
    void invalidationClearsCompletionPathAndBlocksResponses() {
        AssessmentProgress progress = AssessmentProgress.start(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0)
                .advance(0L, 1L, 10, T0.plusSeconds(5));
        AssessmentProgress invalidated = progress.invalidate(1L, T0.plusSeconds(15));
        assertEquals(AssessmentProgressStatus.INVALIDATED, invalidated.stage());
        assertEquals(null, invalidated.completedAt());
        assertFalse(invalidated.acceptsResponses());
        assertThrows(
                IllegalStateException.class,
                () -> invalidated.advance(2L, 3L, 11, T0.plusSeconds(20)));
    }

    @Test
    void optimisticServerRevisionConflicts() {
        AssessmentProgress progress = AssessmentProgress.start(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        assertThrows(
                IllegalStateException.class, () -> progress.advance(9L, 1L, 1, T0.plusSeconds(1)));
        AssessmentProgress advanced = progress.advance(0L, 1L, 100, T0.plusSeconds(1));
        assertThrows(
                IllegalStateException.class,
                () -> advanced.complete(0L, 2L, T0.plusSeconds(2)));
    }

    @Test
    void completionRequiresFullOrdinalCoverage() {
        AssessmentProgress progress = AssessmentProgress.start(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0)
                .advance(0L, 1L, 50, T0.plusSeconds(1));
        assertThrows(
                IllegalStateException.class, () -> progress.complete(1L, 2L, T0.plusSeconds(2)));
    }
}
