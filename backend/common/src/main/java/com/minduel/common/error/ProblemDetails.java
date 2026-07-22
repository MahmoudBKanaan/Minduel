package com.minduel.common.error;

import java.net.URI;
import java.util.UUID;

/** Safe outcome boundary object; diagnostic internals are deliberately impossible to attach. */
public record ProblemDetails(URI type, String title, int status, String code, UUID correlationId, boolean retryable) {
    public ProblemDetails {
        if (type == null
                || title == null
                || title.isBlank()
                || (status != 200 && (status < 400 || status > 599))
                || code == null
                || correlationId == null) {
            throw new IllegalArgumentException("Complete safe problem details required");
        }
    }
}
