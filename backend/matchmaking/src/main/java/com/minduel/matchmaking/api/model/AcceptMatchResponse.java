package com.minduel.matchmaking.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record AcceptMatchResponse(UUID matchId, State state, OffsetDateTime leaseExpiresAt, UUID battleId) {
    public enum State {
        PENDING,
        ACCEPTED,
        DECLINED,
        EXPIRED
    }
}
