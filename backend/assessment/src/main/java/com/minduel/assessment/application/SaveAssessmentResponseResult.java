package com.minduel.assessment.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record SaveAssessmentResponseResult(
        UUID itemId, int answer, OffsetDateTime savedAt, long serverRevision, Progress progress) {
    public record Progress(int answeredItems, Integer nextOrder, boolean complete,
            int batchStartOrder, int batchEndOrder, boolean gameReady) {
        public Progress(int answeredItems, Integer nextOrder, boolean complete) {
            this(answeredItems, nextOrder, complete, 1, 8, answeredItems >= 8);
        }
    }
}
