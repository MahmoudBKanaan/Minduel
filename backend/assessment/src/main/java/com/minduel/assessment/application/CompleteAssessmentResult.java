package com.minduel.assessment.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CompleteAssessmentResult(
        UUID vectorVersionId,
        QualityState qualityState,
        OffsetDateTime completedAt,
        boolean matchingEligible) {
    public enum QualityState {
        VALID,
        REVIEW_REQUIRED,
        RETAKE_REQUIRED
    }
}
