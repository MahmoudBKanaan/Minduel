package com.minduel.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/** Device persistence model; API responses must use participant-safe contract records. */
@Entity
@Table(name = "device", schema = "minduel")
public class DeviceEntity implements Persistable<UUID> {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Column(name = "platform", nullable = false, updatable = false, length = 20)
    private String platform;

    @Column(name = "app_version", nullable = false, length = 40)
    private String appVersion;

    @Column(name = "risk_state", nullable = false, length = 32)
    private String riskState;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected DeviceEntity() {}

    public DeviceEntity(
            UUID id,
            UUID accountId,
            String displayName,
            String platform,
            String appVersion,
            String riskState,
            Instant createdAt,
            Instant lastSeenAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.displayName = requireNonBlank(displayName, "displayName");
        this.platform = requireNonBlank(platform, "platform");
        this.appVersion = requireNonBlank(appVersion, "appVersion");
        this.riskState = requireNonBlank(riskState, "riskState");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.lastSeenAt = Objects.requireNonNull(lastSeenAt, "lastSeenAt");
        if (lastSeenAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("lastSeenAt must not precede createdAt");
        }
    }

    @Override
    public UUID getId() {
        return id;
    }

    /**
     * Device rows are create-only through the repository. Assigned UUIDs must
     * still use EntityManager.persist so concurrent duplicate registration is
     * rejected by the database primary key instead of being merged as an
     * update.
     */
    @Override
    public boolean isNew() {
        return true;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPlatform() {
        return platform;
    }

    public String getAppVersion() {
        return appVersion;
    }

    public String getRiskState() {
        return riskState;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void recordSeen(Instant seenAt, String currentAppVersion) {
        Instant required = Objects.requireNonNull(seenAt, "seenAt");
        if (required.isBefore(lastSeenAt)) {
            throw new IllegalArgumentException("lastSeenAt cannot move backwards");
        }
        lastSeenAt = required;
        appVersion = requireNonBlank(currentAppVersion, "currentAppVersion");
    }

    public void revoke(Instant at) {
        Instant required = Objects.requireNonNull(at, "at");
        if (required.isBefore(createdAt)) {
            throw new IllegalArgumentException("revokedAt must not precede createdAt");
        }
        revokedAt = required;
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }
}
