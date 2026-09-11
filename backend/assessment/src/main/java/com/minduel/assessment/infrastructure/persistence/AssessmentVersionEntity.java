package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal assessment catalogue entity; never expose it from an API. */
@Entity
@Table(name = "assessment_version", schema = "minduel")
public class AssessmentVersionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "semantic_version", nullable = false, updatable = false, unique = true, length = 30)
    private String semanticVersion;

    @Column(name = "lifecycle", nullable = false, length = 20)
    private String lifecycle;

    @Column(name = "expected_items", nullable = false, updatable = false)
    private int expectedItems;

    @Column(name = "algorithm_version", nullable = false, updatable = false, length = 40)
    private String algorithmVersion;

    @Column(name = "content_hash", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String contentHash;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AssessmentVersionEntity() {}

    public AssessmentVersionEntity(
            UUID id,
            String semanticVersion,
            String lifecycle,
            int expectedItems,
            String algorithmVersion,
            String contentHash,
            UUID approvedBy,
            Instant publishedAt,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.semanticVersion = Objects.requireNonNull(semanticVersion, "semanticVersion");
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
        this.expectedItems = expectedItems;
        this.algorithmVersion = Objects.requireNonNull(algorithmVersion, "algorithmVersion");
        this.contentHash = Objects.requireNonNull(contentHash, "contentHash");
        this.approvedBy = approvedBy;
        this.publishedAt = publishedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID getId() {
        return id;
    }

    public String getSemanticVersion() {
        return semanticVersion;
    }

    public String getLifecycle() {
        return lifecycle;
    }

    public int getExpectedItems() {
        return expectedItems;
    }

    public String getAlgorithmVersion() {
        return algorithmVersion;
    }

    public String getContentHash() {
        return contentHash;
    }

    public UUID getApprovedBy() {
        return approvedBy;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
