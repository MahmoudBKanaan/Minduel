package com.minduel.privacy.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RequestExportResult(UUID requestId, Status status, OffsetDateTime requestedAt) {
    public enum Status {
        REQUESTED
    }
}
