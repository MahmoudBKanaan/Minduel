package com.minduel.safety.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CreateReportResult(UUID reportId, Status status, OffsetDateTime submittedAt, UUID blockId) {
    public enum Status {
        SUBMITTED
    }
}
