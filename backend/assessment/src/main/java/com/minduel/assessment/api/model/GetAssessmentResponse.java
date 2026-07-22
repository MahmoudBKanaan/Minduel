package com.minduel.assessment.api.model;

import jakarta.annotation.Generated;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetAssessmentResponse(
        UUID assessmentVersionId, int totalItems, Progress progress, List<Item> items) {
    public GetAssessmentResponse {
        items = List.copyOf(items);
    }

    public record Progress(int answeredItems, Integer nextOrder, boolean complete) {}

    public record Item(UUID id, int order, String wording, String optionA, String optionB) {}
}
