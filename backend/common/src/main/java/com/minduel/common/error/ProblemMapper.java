package com.minduel.common.error;

import java.net.URI;
import java.util.UUID;

public final class ProblemMapper {
    public ProblemDetails map(ErrorCode errorCode, UUID correlationId) {
        if (errorCode == null || correlationId == null)
            throw new IllegalArgumentException("Error code and correlation ID required");
        return new ProblemDetails(
                URI.create("/problems/"
                        + errorCode.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-')),
                errorCode.localisationKey(),
                errorCode.httpStatus(),
                errorCode.name(),
                correlationId,
                errorCode.retryable());
    }
}
