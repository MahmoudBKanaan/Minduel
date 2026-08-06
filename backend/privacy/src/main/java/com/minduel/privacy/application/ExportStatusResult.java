package com.minduel.privacy.application;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ExportStatusResult(
        UUID requestId, Status status, OffsetDateTime requestedAt, OffsetDateTime expiresAt, URI downloadUrl) {
    public enum Status {
        REQUESTED,
        PROCESSING,
        READY,
        EXPIRED,
        FAILED
    }
}
