package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One binary self-report response (KB affinity assessment — input only, not diagnosis). Exactly one
 * {@code -1}/{@code +1} answer per item per progress; replacement is idempotent by client command
 * while progress remains {@code IN_PROGRESS}.
 */
public record AssessmentResponse(
        UUID id,
        UUID progressId,
        UUID itemId,
        short answer,
        UUID clientCommandId,
        Instant answeredAt,
        Instant updatedAt) {
    public static final short ANSWER_NEGATIVE = -1;
    public static final short ANSWER_POSITIVE = 1;

    public AssessmentResponse {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(progressId, "progressId");
        Objects.requireNonNull(itemId, "itemId");
        if (answer != ANSWER_NEGATIVE && answer != ANSWER_POSITIVE) {
            throw new IllegalArgumentException("answer must be -1 or 1");
        }
        Objects.requireNonNull(clientCommandId, "clientCommandId");
        Objects.requireNonNull(answeredAt, "answeredAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        if (updatedAt.isBefore(answeredAt)) {
            throw new IllegalArgumentException("updatedAt must not precede answeredAt");
        }
    }

    public static AssessmentResponse capture(
            UUID id,
            UUID progressId,
            UUID itemId,
            short answer,
            UUID clientCommandId,
            Instant answeredAt) {
        return new AssessmentResponse(id, progressId, itemId, answer, clientCommandId, answeredAt, answeredAt);
    }

    public boolean isNegative() {
        return answer == ANSWER_NEGATIVE;
    }

    public boolean isPositive() {
        return answer == ANSWER_POSITIVE;
    }

    /**
     * Idempotent replacement before completion: same progress/item identity, new answer and/or
     * client command, monotonic {@code updatedAt}. Rejects when progress no longer accepts
     * responses.
     */
    public AssessmentResponse replaceBeforeCompletion(
            AssessmentProgress progress,
            short nextAnswer,
            UUID nextClientCommandId,
            Instant nextUpdatedAt) {
        Objects.requireNonNull(progress, "progress");
        Objects.requireNonNull(nextClientCommandId, "nextClientCommandId");
        Objects.requireNonNull(nextUpdatedAt, "nextUpdatedAt");
        if (!progress.id().equals(progressId)) {
            throw new IllegalArgumentException("progress does not own this response");
        }
        if (!progress.acceptsResponses()) {
            throw new IllegalStateException("responses are immutable after completion or invalidation");
        }
        if (nextAnswer != ANSWER_NEGATIVE && nextAnswer != ANSWER_POSITIVE) {
            throw new IllegalArgumentException("answer must be -1 or 1");
        }
        if (nextUpdatedAt.isBefore(updatedAt)) {
            throw new IllegalArgumentException("updatedAt must not go backwards");
        }
        // Idempotent no-op: same answer and same command → return this instance.
        if (nextAnswer == answer && nextClientCommandId.equals(clientCommandId)) {
            return this;
        }
        return new AssessmentResponse(
                id, progressId, itemId, nextAnswer, nextClientCommandId, answeredAt, nextUpdatedAt);
    }

    /**
     * Applies a client command: if the command id already matches, returns this (idempotent
     * replay); otherwise replaces the answer under an in-progress progress.
     */
    public AssessmentResponse applyClientCommand(
            AssessmentProgress progress, short nextAnswer, UUID clientCommandId, Instant at) {
        Objects.requireNonNull(clientCommandId, "clientCommandId");
        if (clientCommandId.equals(this.clientCommandId) && nextAnswer == answer) {
            return this;
        }
        return replaceBeforeCompletion(progress, nextAnswer, clientCommandId, at);
    }
}
