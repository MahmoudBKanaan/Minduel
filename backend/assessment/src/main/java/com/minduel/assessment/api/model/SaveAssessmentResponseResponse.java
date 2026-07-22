package com.minduel.assessment.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record SaveAssessmentResponseResponse(
        UUID itemId, int answer, OffsetDateTime savedAt, long serverRevision, Progress progress) {
    public record Progress(int answeredItems, Integer nextOrder, boolean complete) {}
}
