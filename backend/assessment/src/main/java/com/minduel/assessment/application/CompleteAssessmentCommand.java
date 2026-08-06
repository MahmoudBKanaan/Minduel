package com.minduel.assessment.application;

import com.minduel.common.language.LanguageCode;
import java.util.Objects;
import java.util.UUID;

public record CompleteAssessmentCommand(
        UUID assessmentVersionId, long expectedRevision, String idempotencyKey, String language) {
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
        // Ticket 2325: explicit en|ar only (default en when omitted by older clients).
        if (language == null || language.isBlank()) {
            language = LanguageCode.EN;
        } else {
            language = LanguageCode.parseExplicit(language).value();
        }
    }

    /** Backward-compatible factory defaulting language to en. */
    public static CompleteAssessmentCommand of(UUID assessmentVersionId, long expectedRevision, String idempotencyKey) {
        return new CompleteAssessmentCommand(assessmentVersionId, expectedRevision, idempotencyKey, LanguageCode.EN);
    }
}
