package com.minduel.matchmaking.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RespondToMatchResult(UUID matchId, State state, OffsetDateTime leaseExpiresAt, UUID battleId) {
    public enum State {
        PENDING,
        ACCEPTED,
        DECLINED,
        EXPIRED
    }
}
