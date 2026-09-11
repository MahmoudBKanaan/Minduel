package com.minduel.safety.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CreateAppealResult(UUID appealId, Status status, OffsetDateTime submittedAt) {
    public enum Status {
        SUBMITTED
    }
}
