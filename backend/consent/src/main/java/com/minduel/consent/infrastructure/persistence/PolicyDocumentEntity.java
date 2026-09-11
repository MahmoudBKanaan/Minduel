package com.minduel.consent.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Policy governance persistence model; API responses use dedicated policy contracts. */
@Entity
@Table(name = "policy_document", schema = "minduel")
public class PolicyDocumentEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "policy_type", nullable = false, updatable = false, length = 40)
    private String policyType;

    @Column(name = "version", nullable = false, updatable = false, length = 40)
    private String version;

    @Column(name = "lifecycle", nullable = false, length = 20)
    private String lifecycle;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "effective_at")
    private Instant effectiveAt;

    @Column(name = "content_hash", nullable = false, updatable = false, columnDefinition = "char(64)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String contentHash;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "approved_by")
    private UUID approvedBy;

    protected PolicyDocumentEntity() {}

    public PolicyDocumentEntity(
            UUID id,
            String policyType,
            String version,
            String lifecycle,
            Instant publishedAt,
            Instant effectiveAt,
            String contentHash,
            UUID createdBy,
            UUID approvedBy) {
        this.id = Objects.requireNonNull(id, "id");
        this.policyType = requireNonBlank(policyType, "policyType");
        this.version = requireNonBlank(version, "version");
        this.lifecycle = requireNonBlank(lifecycle, "lifecycle");
        this.publishedAt = publishedAt;
        this.effectiveAt = effectiveAt;
        this.contentHash = requireSha256(contentHash);
        this.createdBy = Objects.requireNonNull(createdBy, "createdBy");
        if (createdBy.equals(approvedBy)) {
            throw new IllegalArgumentException("creator and approver must differ");
        }
        this.approvedBy = approvedBy;
    }

    public UUID getId() {
        return id;
    }

    public String getPolicyType() {
        return policyType;
    }

    public String getVersion() {
        return version;
    }

    public String getLifecycle() {
        return lifecycle;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getEffectiveAt() {
        return effectiveAt;
    }

    public String getContentHash() {
        return contentHash;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }

    private static String requireSha256(String value) {
        String required = Objects.requireNonNull(value, "contentHash");
        if (!required.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("contentHash must be a lowercase SHA-256 value");
        }
        return required;
    }
}
