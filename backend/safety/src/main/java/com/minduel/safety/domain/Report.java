package com.minduel.safety.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Safety report with encrypted optional note content. */
public record Report(
        UUID id,
        UUID reporterAccountId,
        UUID targetAccountId,
        UUID battleId,
        String reasonCode,
        byte[] noteCiphertext,
        String severity,
        String status,
        Instant createdAt) {
    private static final Set<String> SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");
    private static final Set<String> STATUSES =
            Set.of("SUBMITTED", "TRIAGED", "INVESTIGATING", "RESOLVED", "DISMISSED");

    public Report {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(reporterAccountId, "reporterAccountId");
        Objects.requireNonNull(targetAccountId, "targetAccountId");
        Objects.requireNonNull(reasonCode, "reasonCode");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        noteCiphertext = noteCiphertext == null ? null : noteCiphertext.clone();
        if (reporterAccountId.equals(targetAccountId)) {
            throw new IllegalArgumentException("reporter and target must differ");
        }
        if (reasonCode.isBlank() || reasonCode.length() > 60) {
            throw new IllegalArgumentException("reasonCode must contain 1..60 characters");
        }
        if (!SEVERITIES.contains(severity) || !STATUSES.contains(status)) {
            throw new IllegalArgumentException("unsupported report severity or status");
        }
    }

    @Override
    public byte[] noteCiphertext() {
        return noteCiphertext == null ? null : noteCiphertext.clone();
    }

    @Override
    public boolean equals(Object candidate) {
        if (this == candidate) {
            return true;
        }
        if (!(candidate instanceof Report other)) {
            return false;
        }
        return id.equals(other.id)
                && reporterAccountId.equals(other.reporterAccountId)
                && targetAccountId.equals(other.targetAccountId)
                && Objects.equals(battleId, other.battleId)
                && reasonCode.equals(other.reasonCode)
                && Arrays.equals(noteCiphertext, other.noteCiphertext)
                && severity.equals(other.severity)
                && status.equals(other.status)
                && createdAt.equals(other.createdAt);
    }

    @Override
    public int hashCode() {
        int result =
                Objects.hash(id, reporterAccountId, targetAccountId, battleId, reasonCode, severity, status, createdAt);
        return 31 * result + Arrays.hashCode(noteCiphertext);
    }
}
