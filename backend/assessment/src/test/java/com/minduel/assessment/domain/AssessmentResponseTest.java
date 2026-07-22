package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class AssessmentResponseTest {
    private static final Instant T0 = Instant.parse("2026-07-25T11:00:00Z");

    @Test
    void modelsExactlyOneBinaryAnswerPerItem() {
        UUID progressId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        AssessmentResponse negative = AssessmentResponse.capture(
                UUID.randomUUID(),
                progressId,
                itemId,
                AssessmentResponse.ANSWER_NEGATIVE,
                UUID.randomUUID(),
                T0);
        assertTrue(negative.isNegative());
        assertEquals((short) -1, negative.answer());

        AssessmentResponse positive = AssessmentResponse.capture(
                UUID.randomUUID(),
                progressId,
                itemId,
                AssessmentResponse.ANSWER_POSITIVE,
                UUID.randomUUID(),
                T0);
        assertTrue(positive.isPositive());

        assertThrows(
                IllegalArgumentException.class,
                () -> AssessmentResponse.capture(
                        UUID.randomUUID(), progressId, itemId, (short) 0, UUID.randomUUID(), T0));
    }

    @Test
    void idempotentCommandReplacementBeforeCompletion() {
        AssessmentProgress progress = AssessmentProgress.start(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        UUID commandA = UUID.randomUUID();
        AssessmentResponse first = AssessmentResponse.capture(
                UUID.randomUUID(),
                progress.id(),
                UUID.randomUUID(),
                AssessmentResponse.ANSWER_POSITIVE,
                commandA,
                T0);

        // Same command + same answer → idempotent identity.
        assertSame(first, first.applyClientCommand(progress, AssessmentResponse.ANSWER_POSITIVE, commandA, T0.plusSeconds(1)));

        UUID commandB = UUID.randomUUID();
        AssessmentResponse replaced = first.replaceBeforeCompletion(
                progress, AssessmentResponse.ANSWER_NEGATIVE, commandB, T0.plusSeconds(5));
        assertEquals(AssessmentResponse.ANSWER_NEGATIVE, replaced.answer());
        assertEquals(commandB, replaced.clientCommandId());
        assertEquals(first.id(), replaced.id());
        assertEquals(first.itemId(), replaced.itemId());
        assertEquals(T0, replaced.answeredAt());
        assertEquals(T0.plusSeconds(5), replaced.updatedAt());
    }

    @Test
    void rejectsReplacementAfterCompletionOrInvalidation() {
        AssessmentProgress open = AssessmentProgress.start(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        AssessmentResponse response = AssessmentResponse.capture(
                UUID.randomUUID(),
                open.id(),
                UUID.randomUUID(),
                AssessmentResponse.ANSWER_POSITIVE,
                UUID.randomUUID(),
                T0);
        AssessmentProgress completed = open.advance(0L, 1L, 100, T0.plusSeconds(1)).complete(1L, 2L, T0.plusSeconds(2));
        assertThrows(
                IllegalStateException.class,
                () -> response.replaceBeforeCompletion(
                        completed,
                        AssessmentResponse.ANSWER_NEGATIVE,
                        UUID.randomUUID(),
                        T0.plusSeconds(3)));

        AssessmentProgress invalidated = AssessmentProgress.start(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0)
                .invalidate(0L, T0.plusSeconds(1));
        AssessmentResponse other = AssessmentResponse.capture(
                UUID.randomUUID(),
                invalidated.id(),
                UUID.randomUUID(),
                AssessmentResponse.ANSWER_POSITIVE,
                UUID.randomUUID(),
                T0);
        assertThrows(
                IllegalStateException.class,
                () -> other.applyClientCommand(
                        invalidated, AssessmentResponse.ANSWER_NEGATIVE, UUID.randomUUID(), T0.plusSeconds(2)));
    }

    @Test
    void rejectsProgressMismatchAndBackwardUpdatedAt() {
        AssessmentProgress progress = AssessmentProgress.start(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        AssessmentResponse response = AssessmentResponse.capture(
                UUID.randomUUID(),
                progress.id(),
                UUID.randomUUID(),
                AssessmentResponse.ANSWER_POSITIVE,
                UUID.randomUUID(),
                T0);
        AssessmentProgress other = AssessmentProgress.start(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
        assertThrows(
                IllegalArgumentException.class,
                () -> response.replaceBeforeCompletion(
                        other, AssessmentResponse.ANSWER_NEGATIVE, UUID.randomUUID(), T0.plusSeconds(1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> response.replaceBeforeCompletion(
                        progress,
                        AssessmentResponse.ANSWER_NEGATIVE,
                        UUID.randomUUID(),
                        T0.minusSeconds(1)));
    }
}
