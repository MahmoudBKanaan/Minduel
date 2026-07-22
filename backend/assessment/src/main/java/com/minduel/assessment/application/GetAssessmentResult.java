package com.minduel.assessment.application;

import java.util.List;
import java.util.UUID;

public record GetAssessmentResult(
        UUID assessmentVersionId, int totalItems, Progress progress, List<Item> items) {
    public GetAssessmentResult {
        items = List.copyOf(items);
    }

    public record Progress(int answeredItems, Integer nextOrder, boolean complete) {}

    public record Item(UUID id, int order, String wording, String optionA, String optionB) {}
}
