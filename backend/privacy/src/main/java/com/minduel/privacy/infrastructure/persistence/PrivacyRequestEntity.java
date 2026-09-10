package com.minduel.privacy.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/** Internal privacy export/deletion request row; never return this entity from an API. */
@Entity
@Table(name = "privacy_request", schema = "minduel")
public class PrivacyRequestEntity implements Persistable<UUID> {
    private static final Set<String> TYPES = Set.of("EXPORT", "DELETION");
    private static final Set<String> STATUSES =
            Set.of("REQUESTED", "RESTRICTED", "PROCESSING", "READY", "COMPLETED", "FAILED", "EXPIRED", "RECOVERED");

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "type", nullable = false, updatable = false, length = 20)
    private String type;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "export_object_key", length = 255)
    private String exportObjectKey;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "retained_scope", nullable = false, columnDefinition = "jsonb")
    private List<String> retainedScope;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PrivacyRequestEntity() {}

    public PrivacyRequestEntity(
            UUID id,
            UUID accountId,
            String type,
            String status,
            Instant requestedAt,
            Instant dueAt,
            Instant completedAt,
            String exportObjectKey,
            Instant expiresAt,
            List<String> retainedScope,
            long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.type = Objects.requireNonNull(type, "type");
        this.status = Objects.requireNonNull(status, "status");
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt");
        this.dueAt = Objects.requireNonNull(dueAt, "dueAt");
        this.completedAt = completedAt;
        this.exportObjectKey = exportObjectKey;
        this.expiresAt = expiresAt;
        this.retainedScope = List.copyOf(Objects.requireNonNull(retainedScope, "retainedScope"));
        this.version = version;
        if (!TYPES.contains(type)) {
            throw new IllegalArgumentException("unsupported privacy request type");
        }
        if (!STATUSES.contains(status)) {
            throw new IllegalArgumentException("unsupported privacy request status");
        }
        if (dueAt.isBefore(requestedAt)) {
            throw new IllegalArgumentException("dueAt cannot precede requestedAt");
        }
        if (completedAt != null && completedAt.isBefore(requestedAt)) {
            throw new IllegalArgumentException("completedAt cannot precede requestedAt");
        }
        if (expiresAt != null && expiresAt.isBefore(requestedAt)) {
            throw new IllegalArgumentException("expiresAt cannot precede requestedAt");
        }
        if (exportObjectKey != null && (exportObjectKey.isBlank() || exportObjectKey.length() > 255)) {
            throw new IllegalArgumentException("exportObjectKey must contain 1..255 characters");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
    }

    @Override
    public UUID getId() {
        return id;
    }

    /**
     * Privacy requests are created only through {@code submit}. Assigned UUIDs must
     * use persist so concurrent duplicate identity is rejected by the primary key
     * instead of being merged as an update of the first writer.
     */
    @Override
    public boolean isNew() {
        return true;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getType() {
        return type;
    }

    public String getStatus() {
        return status;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public String getExportObjectKey() {
        return exportObjectKey;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public List<String> getRetainedScope() {
        return new ArrayList<>(retainedScope);
    }

    public long getVersion() {
        return version;
    }
}
