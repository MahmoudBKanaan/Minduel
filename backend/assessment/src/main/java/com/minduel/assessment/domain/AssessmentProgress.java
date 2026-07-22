package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Owner-scoped state for a versioned assessment attempt (KB FR-006). Models {@code IN_PROGRESS},
 * {@code COMPLETED} and {@code INVALIDATED} with server revision and last ordinal for resume and
 * optimistic concurrency.
 */
public record AssessmentProgress(
        UUID id,
        UUID accountId,
        UUID assessmentVersionId,
        String status,
        int lastOrdinal,
        long clientRevision,
        long serverRevision,
        Instant startedAt,
        Instant updatedAt,
        Instant completedAt) {
    public static final int MIN_ORDINAL = 0;
    public static final int MAX_ORDINAL = 100;

    public AssessmentProgress {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        AssessmentProgressStatus stage = AssessmentProgressStatus.parse(status);
        status = stage.name();
        if (lastOrdinal < MIN_ORDINAL || lastOrdinal > MAX_ORDINAL) {
            throw new IllegalArgumentException("lastOrdinal must be between 0 and 100");
        }
        if (clientRevision < 0 || serverRevision < 0) {
            throw new IllegalArgumentException("revisions must be nonnegative");
        }
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        if (updatedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("updatedAt must not precede startedAt");
        }
        if ((stage == AssessmentProgressStatus.COMPLETED) != (completedAt != null)) {
            throw new IllegalArgumentException("completedAt must match COMPLETED status");
        }
        if (completedAt != null && completedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("completedAt must not precede startedAt");
        }
    }

    public AssessmentProgressStatus stage() {
        return AssessmentProgressStatus.parse(status);
    }

    public static AssessmentProgress start(
            UUID id,
            UUID accountId,
            UUID assessmentVersionId,
            Instant startedAt) {
        return new AssessmentProgress(
                id,
                accountId,
                assessmentVersionId,
                AssessmentProgressStatus.IN_PROGRESS.name(),
                MIN_ORDINAL,
                0L,
                0L,
                startedAt,
                startedAt,
                null);
    }

    public boolean isInProgress() {
        return stage() == AssessmentProgressStatus.IN_PROGRESS;
    }

    public boolean acceptsResponses() {
        return stage().acceptsResponses();
    }

    /**
     * Advances last ordinal and revisions while {@code IN_PROGRESS}. {@code expectedServerRevision}
     * must match current server revision (optimistic concurrency).
     */
    public AssessmentProgress advance(
            long expectedServerRevision, long clientRevision, int newLastOrdinal, Instant updatedAt) {
        Objects.requireNonNull(updatedAt, "updatedAt");
        if (!isInProgress()) {
            throw new IllegalStateException("only IN_PROGRESS assessments can advance");
        }
        if (expectedServerRevision != serverRevision) {
            throw new IllegalStateException("server revision conflict");
        }
        if (clientRevision < this.clientRevision) {
            throw new IllegalArgumentException("clientRevision must not go backwards");
        }
        if (newLastOrdinal < lastOrdinal || newLastOrdinal > MAX_ORDINAL) {
            throw new IllegalArgumentException("lastOrdinal must not decrease and must be <= 100");
        }
        if (updatedAt.isBefore(this.updatedAt)) {
            throw new IllegalArgumentException("updatedAt must not precede current updatedAt");
        }
        return new AssessmentProgress(
                id,
                accountId,
                assessmentVersionId,
                AssessmentProgressStatus.IN_PROGRESS.name(),
                newLastOrdinal,
                clientRevision,
                serverRevision + 1,
                startedAt,
                updatedAt,
                null);
    }

    public AssessmentProgress complete(long expectedServerRevision, long clientRevision, Instant completedAt) {
        Objects.requireNonNull(completedAt, "completedAt");
        if (!isInProgress()) {
            throw new IllegalStateException("only IN_PROGRESS assessments can complete");
        }
        if (expectedServerRevision != serverRevision) {
            throw new IllegalStateException("server revision conflict");
        }
        if (lastOrdinal < MAX_ORDINAL) {
            throw new IllegalStateException("completion requires lastOrdinal 100");
        }
        if (completedAt.isBefore(updatedAt)) {
            throw new IllegalArgumentException("completedAt must not precede updatedAt");
        }
        return new AssessmentProgress(
                id,
                accountId,
                assessmentVersionId,
                AssessmentProgressStatus.COMPLETED.name(),
                lastOrdinal,
                clientRevision,
                serverRevision + 1,
                startedAt,
                completedAt,
                completedAt);
    }

    public AssessmentProgress invalidate(long expectedServerRevision, Instant invalidatedAt) {
        Objects.requireNonNull(invalidatedAt, "invalidatedAt");
        if (!isInProgress()) {
            throw new IllegalStateException("only IN_PROGRESS assessments can be invalidated");
        }
        if (expectedServerRevision != serverRevision) {
            throw new IllegalStateException("server revision conflict");
        }
        return new AssessmentProgress(
                id,
                accountId,
                assessmentVersionId,
                AssessmentProgressStatus.INVALIDATED.name(),
                lastOrdinal,
                clientRevision,
                serverRevision + 1,
                startedAt,
                invalidatedAt,
                null);
    }
}
