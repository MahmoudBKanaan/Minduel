package com.minduel.assessment.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record CompleteAssessmentResponse(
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
