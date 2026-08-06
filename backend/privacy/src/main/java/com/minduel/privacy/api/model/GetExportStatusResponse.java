package com.minduel.privacy.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.annotation.Generated;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GetExportStatusResponse(
        UUID requestId, Status status, OffsetDateTime requestedAt, OffsetDateTime expiresAt, URI downloadUrl) {
    public enum Status {
        REQUESTED,
        PROCESSING,
        READY,
        EXPIRED,
        FAILED
    }
}
