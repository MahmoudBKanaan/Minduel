package com.minduel.identity.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ListSessionsResult(List<Session> sessions) {
    public ListSessionsResult {
        sessions = List.copyOf(sessions);
    }

    public record Session(
            UUID sessionId,
            String deviceName,
            Instant createdAt,
            Instant lastSeenAt,
            boolean current,
            RiskState riskState) {}

    public enum RiskState {
        NORMAL,
        ELEVATED,
        HIGH
    }
}
