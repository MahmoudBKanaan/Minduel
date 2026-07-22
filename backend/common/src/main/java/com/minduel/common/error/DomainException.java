package com.minduel.common.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Domain failure carrying a stable {@link ErrorCode} and allow-listed safe metadata only.
 *
 * <p>Raw exception messages, stack traces and private diagnostics must never be returned to users.
 * {@link #getMessage()} is a fixed safe token; causes are retained for logging but redacted from
 * client-facing views.
 */
public class DomainException extends RuntimeException implements GlobalProblemHandler.ClassifiedProblem {
    /** Metadata keys permitted on client-safe problem payloads. */
    public static final Set<String> SAFE_METADATA_KEYS = Set.of(
            "field",
            "resource",
            "limit",
            "retryAfterSeconds",
            "language",
            "operation",
            "state");

    private static final String SAFE_MESSAGE_PREFIX = "domain.";

    private final ErrorCode errorCode;
    private final Map<String, String> safeMetadata;
    private final UUID correlationId;

    public DomainException(ErrorCode errorCode) {
        this(errorCode, Map.of(), null, null);
    }

    public DomainException(ErrorCode errorCode, Map<String, String> metadata) {
        this(errorCode, metadata, null, null);
    }

    public DomainException(ErrorCode errorCode, Map<String, String> metadata, UUID correlationId) {
        this(errorCode, metadata, correlationId, null);
    }

    public DomainException(
            ErrorCode errorCode, Map<String, String> metadata, UUID correlationId, Throwable cause) {
        super(safeMessage(errorCode), cause, false, false);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
        this.safeMetadata = sanitizeMetadata(metadata);
        this.correlationId = correlationId;
    }

    private static String safeMessage(ErrorCode errorCode) {
        return SAFE_MESSAGE_PREFIX + errorCode.name().toLowerCase();
    }

    static Map<String, String> sanitizeMetadata(Map<String, String> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return Map.of();
        }
        Map<String, String> copy = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : metadata.entrySet()) {
            String key = entry.getKey();
            if (key == null || !SAFE_METADATA_KEYS.contains(key)) {
                continue;
            }
            String value = entry.getValue();
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (trimmed.isEmpty() || trimmed.length() > 128) {
                continue;
            }
            if (looksLikePrivateRaw(trimmed)) {
                continue;
            }
            copy.put(key, trimmed);
        }
        return Collections.unmodifiableMap(copy);
    }

    private static boolean looksLikePrivateRaw(String value) {
        String lower = value.toLowerCase();
        return lower.contains("@")
                || lower.contains("password")
                || lower.contains("token")
                || lower.contains("bearer ")
                || lower.contains("stack")
                || lower.contains("exception");
    }

    @Override
    public ErrorCode errorCode() {
        return errorCode;
    }

    public Map<String, String> safeMetadata() {
        return safeMetadata;
    }

    public UUID correlationId() {
        return correlationId;
    }

    /**
     * Client-safe summary: stable code + allow-listed metadata only. Never includes cause messages.
     */
    public Map<String, Object> clientSafeView() {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("code", errorCode.name());
        view.put("localisationKey", errorCode.localisationKey());
        view.put("retryable", errorCode.retryable());
        view.put("httpStatus", errorCode.httpStatus());
        if (correlationId != null) {
            view.put("correlationId", correlationId.toString());
        }
        if (!safeMetadata.isEmpty()) {
            view.put("metadata", safeMetadata);
        }
        return Collections.unmodifiableMap(view);
    }

    /**
     * Redacted diagnostic string for logs: code and metadata only; cause class name without message.
     */
    public String redactedLogDetail() {
        StringBuilder sb = new StringBuilder(errorCode.name());
        if (!safeMetadata.isEmpty()) {
            sb.append(" metadata=").append(safeMetadata);
        }
        Throwable cause = getCause();
        if (cause != null) {
            sb.append(" causeType=").append(cause.getClass().getName());
            // Deliberately omit cause.getMessage()
        }
        return sb.toString();
    }

    @Override
    public String getLocalizedMessage() {
        return getMessage();
    }
}
