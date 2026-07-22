package com.minduel.identity.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record ListSessionsResponse(List<Session> sessions) {
    public ListSessionsResponse {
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
