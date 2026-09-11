package com.minduel.safety.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record CreateReportResponse(UUID reportId, Status status, OffsetDateTime submittedAt, UUID blockId) {
    public enum Status {
        SUBMITTED
    }
}
