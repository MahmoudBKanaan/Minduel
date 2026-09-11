package com.minduel.assessment.api.model;

import jakarta.annotation.Generated;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetAssessmentResponse(UUID assessmentVersionId, int totalItems, Progress progress, List<Item> items) {
    public GetAssessmentResponse {
        items = List.copyOf(items);
    }

    public record Progress(int answeredItems, Integer nextOrder, boolean complete,
            long serverRevision, int batchStartOrder, int batchEndOrder, boolean gameReady) {
        public Progress(int answeredItems, Integer nextOrder, boolean complete) {
            this(answeredItems, nextOrder, complete, answeredItems, 1, 8, answeredItems >= 8);
        }
    }

    public record Item(UUID id, int order, String wording, String optionA, String optionB,
            int dimensionId, Integer savedAnswer, String contentLanguage) {
        public Item(UUID id, int order, String wording, String optionA, String optionB) {
            this(id, order, wording, optionA, optionB, (order - 1) / 4 + 1, null, "en");
        }
    }
}
