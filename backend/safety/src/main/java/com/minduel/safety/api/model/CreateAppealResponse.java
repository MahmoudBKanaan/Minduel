package com.minduel.safety.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record CreateAppealResponse(UUID appealId, Status status, OffsetDateTime submittedAt) {
    public enum Status {
        SUBMITTED
    }
}
