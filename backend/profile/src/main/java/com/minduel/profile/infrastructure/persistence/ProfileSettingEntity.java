package com.minduel.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Per-field privacy controls; API responses use dedicated visibility and matching contracts. */
@Entity
@Table(name = "profile_setting", schema = "minduel")
public class ProfileSettingEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "field_name", nullable = false, updatable = false, length = 60)
    private String fieldName;

    @Column(name = "visible", nullable = false)
    private boolean visible;

    @Column(name = "matching_enabled", nullable = false)
    private boolean matchingEnabled;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProfileSettingEntity() {}

    public ProfileSettingEntity(
            UUID id,
            UUID accountId,
            String fieldName,
            boolean visible,
            boolean matchingEnabled,
            Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.fieldName = Objects.requireNonNull(fieldName, "fieldName");
        this.visible = visible;
        this.matchingEnabled = matchingEnabled;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getFieldName() {
        return fieldName;
    }

    public boolean isVisible() {
        return visible;
    }

    public boolean isMatchingEnabled() {
        return matchingEnabled;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
