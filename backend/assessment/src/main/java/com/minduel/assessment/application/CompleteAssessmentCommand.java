package com.minduel.assessment.application;

import java.util.Objects;
import java.util.UUID;

public record CompleteAssessmentCommand(
        UUID assessmentVersionId, long expectedRevision, String idempotencyKey) {
    public CompleteAssessmentCommand {
        Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        if (expectedRevision < 0) {
            throw new IllegalArgumentException("expectedRevision must be nonnegative");
        }
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }
}
