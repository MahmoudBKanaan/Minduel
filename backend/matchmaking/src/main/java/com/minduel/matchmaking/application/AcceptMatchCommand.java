package com.minduel.matchmaking.application;

import java.util.UUID;

public record AcceptMatchCommand(UUID matchId, Decision decision, long expectedLeaseVersion, String idempotencyKey) {
    public AcceptMatchCommand {
        if (matchId == null || decision == null || expectedLeaseVersion < 0) {
            throw new IllegalArgumentException("Valid match, decision and lease version are required");
        }
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9._:-]{16,128}$")) {
            throw new IllegalArgumentException("Valid idempotency key required");
        }
    }

    public enum Decision {
        ACCEPT,
        DECLINE
    }
}
