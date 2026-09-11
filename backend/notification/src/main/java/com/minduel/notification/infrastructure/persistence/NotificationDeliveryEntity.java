package com.minduel.notification.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.sql.Types;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.springframework.data.domain.Persistable;

/**
 * Internal delivery ledger row without sensitive payload content; never return this entity from an
 * API.
 */
@Entity
@Table(name = "notification_delivery", schema = "minduel")
public class NotificationDeliveryEntity implements Persistable<UUID> {
    private static final Set<String> LANGUAGES = Set.of("en", "ar");
    private static final Set<String> STATUSES =
            Set.of("PENDING", "SENT", "DELIVERED", "FAILED", "SKIPPED", "INVALID_TOKEN");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "template_key", nullable = false, updatable = false, length = 100)
    private String templateKey;

    @Column(name = "language", nullable = false, updatable = false, length = 2, columnDefinition = "char(2)")
    @JdbcTypeCode(Types.CHAR)
    private String language;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "provider_message_id", length = 255)
    private String providerMessageId;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    protected NotificationDeliveryEntity() {}

    public NotificationDeliveryEntity(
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
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.eventId = Objects.requireNonNull(eventId, "eventId");
        this.templateKey = Objects.requireNonNull(templateKey, "templateKey");
        this.language = Objects.requireNonNull(language, "language");
        this.status = Objects.requireNonNull(status, "status");
        this.providerMessageId = providerMessageId;
        this.attempts = attempts;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.deliveredAt = deliveredAt;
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
        boolean delivered = "DELIVERED".equals(status);
        if (delivered != (deliveredAt != null)) {
            throw new IllegalArgumentException("deliveredAt must agree with DELIVERED status");
        }
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return true;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getTemplateKey() {
        return templateKey;
    }

    public String getLanguage() {
        return language;
    }

    public String getStatus() {
        return status;
    }

    public String getProviderMessageId() {
        return providerMessageId;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }
}
