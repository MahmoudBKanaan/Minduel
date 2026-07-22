package com.minduel.notification.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Internal notification preference row; never return this entity from an API. */
@Entity
@Table(name = "notification_preference", schema = "minduel")
public class NotificationPreferenceEntity {
    @Id
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "match_enabled", nullable = false)
    private boolean matchEnabled;

    @Column(name = "security_enabled", nullable = false)
    private boolean securityEnabled;

    @Column(name = "moderation_enabled", nullable = false)
    private boolean moderationEnabled;

    @Column(name = "operations_enabled", nullable = false)
    private boolean operationsEnabled;

    @Column(name = "marketing_enabled", nullable = false)
    private boolean marketingEnabled;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationPreferenceEntity() {}

    public NotificationPreferenceEntity(
            UUID accountId,
            boolean matchEnabled,
            boolean securityEnabled,
            boolean moderationEnabled,
            boolean operationsEnabled,
            boolean marketingEnabled,
            long version,
            Instant updatedAt) {
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.matchEnabled = matchEnabled;
        this.securityEnabled = securityEnabled;
        this.moderationEnabled = moderationEnabled;
        this.operationsEnabled = operationsEnabled;
        this.marketingEnabled = marketingEnabled;
        this.version = version;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        if (!securityEnabled) {
            throw new IllegalArgumentException("security notifications cannot be disabled");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
    }

    public UUID getAccountId() {
        return accountId;
    }

    public boolean isMatchEnabled() {
        return matchEnabled;
    }

    public boolean isSecurityEnabled() {
        return securityEnabled;
    }

    public boolean isModerationEnabled() {
        return moderationEnabled;
    }

    public boolean isOperationsEnabled() {
        return operationsEnabled;
    }

    public boolean isMarketingEnabled() {
        return marketingEnabled;
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
