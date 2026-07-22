package com.minduel.assessment.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record CompleteAssessmentRequest(
        @NotNull UUID assessmentVersionId, @Min(0) long expectedRevision) {}
