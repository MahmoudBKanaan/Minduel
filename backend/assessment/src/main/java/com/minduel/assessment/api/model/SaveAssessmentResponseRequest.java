package com.minduel.assessment.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record SaveAssessmentResponseRequest(
        UUID itemId,
        @NotNull UUID assessmentVersionId,
        int answer,
        @Min(0) long clientRevision) {
    public SaveAssessmentResponseRequest {
        if (answer != -1 && answer != 1) {
            throw new IllegalArgumentException("answer must be -1 or 1");
        }
    }
}
