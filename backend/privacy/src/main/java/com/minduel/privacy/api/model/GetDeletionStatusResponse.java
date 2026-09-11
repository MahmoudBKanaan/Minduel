package com.minduel.privacy.api.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GetDeletionStatusResponse(
        UUID requestId, Status status, List<String> retainedScopeSummary, OffsetDateTime completedAt) {
    public GetDeletionStatusResponse {
        retainedScopeSummary = List.copyOf(retainedScopeSummary);
    }

    public enum Status {
        NONE,
        REQUESTED,
        RESTRICTED,
        PROCESSING,
        COMPLETED,
        RECOVERED
    }
}
