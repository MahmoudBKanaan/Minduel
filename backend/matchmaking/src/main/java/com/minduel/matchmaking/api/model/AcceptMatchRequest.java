package com.minduel.matchmaking.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Generated("minduel-openapi-contract")
public record AcceptMatchRequest(
        @NotNull Decision decision, @Min(0) long expectedLeaseVersion) {
    public enum Decision {
        ACCEPT,
        DECLINE
    }
}
