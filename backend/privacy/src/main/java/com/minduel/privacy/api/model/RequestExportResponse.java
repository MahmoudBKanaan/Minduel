package com.minduel.privacy.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record RequestExportResponse(UUID requestId, Status status, OffsetDateTime requestedAt) {
    public enum Status {
        REQUESTED
    }
}
