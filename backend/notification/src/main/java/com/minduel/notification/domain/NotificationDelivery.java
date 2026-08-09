package com.minduel.notification.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Delivery ledger entry without message body or other sensitive payload. */
public record NotificationDelivery(
        UUID id,
        UUID accountId,
        UUID eventId,
        String templateKey,
        String language,
        String status,
        String providerMessageId,
        int attempts,
        Instant createdAt,
        Instant deliveredAt) {
    private static final Set<String> LANGUAGES = Set.of("en", "ar");
    private static final Set<String> STATUSES =
            Set.of("PENDING", "SENT", "DELIVERED", "FAILED", "SKIPPED", "INVALID_TOKEN");

    public NotificationDelivery {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(templateKey, "templateKey");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        if (templateKey.isBlank() || templateKey.length() > 100) {
            throw new IllegalArgumentException("templateKey must contain 1..100 characters");
        }
        if (!LANGUAGES.contains(language)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        if (!STATUSES.contains(status)) {
            throw new IllegalArgumentException("unsupported delivery status");
        }
        if (providerMessageId != null && (providerMessageId.isBlank() || providerMessageId.length() > 255)) {
            throw new IllegalArgumentException("providerMessageId must contain 1..255 characters");
        }
        if (attempts < 0) {
            throw new IllegalArgumentException("attempts must be nonnegative");
        }
        if (deliveredAt != null && deliveredAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("deliveredAt cannot precede createdAt");
        }
        if (("DELIVERED".equals(status)) != (deliveredAt != null)) {
            throw new IllegalArgumentException("deliveredAt must agree with DELIVERED status");
        }
    }
}
