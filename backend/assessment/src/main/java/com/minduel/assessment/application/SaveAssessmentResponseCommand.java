package com.minduel.assessment.application;

import java.util.Objects;
import java.util.UUID;

public record SaveAssessmentResponseCommand(
        UUID itemId,
        UUID assessmentVersionId,
        int answer,
        long clientRevision,
        String idempotencyKey) {
    public SaveAssessmentResponseCommand {
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        if (answer != -1 && answer != 1) {
            throw new IllegalArgumentException("answer must be -1 or 1");
        }
        if (clientRevision < 0) {
            throw new IllegalArgumentException("clientRevision must be nonnegative");
        }
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }
}
