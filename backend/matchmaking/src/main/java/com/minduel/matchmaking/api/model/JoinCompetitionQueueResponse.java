package com.minduel.matchmaking.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record JoinCompetitionQueueResponse(
        UUID queueMembershipId, OffsetDateTime joinedAt, String partition, Status status) {
    public enum Status {
        WAITING
    }
}
