package com.minduel.assessment.application.port;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Publishes assessment completion after vector persistence (same unit of work). */
public interface AssessmentCompletionEventPort {
    void publish(AssessmentCompletedEvent event);

    record AssessmentCompletedEvent(
            UUID accountId,
            UUID assessmentVersionId,
            UUID progressId,
            UUID vectorId,
            String qualityState,
            boolean matchingEligible,
            Instant completedAt,
            UUID correlationId) {
        public AssessmentCompletedEvent {
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
            Objects.requireNonNull(progressId, "progressId");
            Objects.requireNonNull(vectorId, "vectorId");
            Objects.requireNonNull(qualityState, "qualityState");
            Objects.requireNonNull(completedAt, "completedAt");
            Objects.requireNonNull(correlationId, "correlationId");
        }
    }
}
