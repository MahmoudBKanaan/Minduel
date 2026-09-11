package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AffinityVectorProvenance;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Restricted derived affinity data; never return this persistence entity from an API. */
@Entity
@Table(name = "affinity_vector", schema = "minduel")
public class AffinityVectorEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "assessment_version_id", nullable = false, updatable = false)
    private UUID assessmentVersionId;

    @Column(name = "vector_version", nullable = false, updatable = false, length = 40)
    private String vectorVersion;

    @Column(name = "algorithm_version", nullable = false, updatable = false, length = 40)
    private String algorithmVersion;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "assessment_language", nullable = false, updatable = false, length = 2, columnDefinition = "char(2)")
    private String assessmentLanguage;

    @Column(name = "calibration_version", nullable = false, updatable = false, length = 40)
    private String calibrationVersion;

    @JdbcTypeCode(SqlTypes.VECTOR)
    @Column(name = "values", nullable = false, updatable = false, columnDefinition = "vector(32)")
    private float[] values;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "confidence_values", nullable = false, updatable = false, columnDefinition = "numeric(8,6)[]")
    private BigDecimal[] confidenceValues;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "quality_flags", nullable = false, updatable = false, columnDefinition = "jsonb")
    private Map<String, Object> qualityFlags;

    @Column(name = "matching_enabled", nullable = false)
    private boolean matchingEnabled;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "superseded_at")
    private Instant supersededAt;

    protected AffinityVectorEntity() {}

    public AffinityVectorEntity(
            UUID id,
            UUID accountId,
            UUID assessmentVersionId,
            String vectorVersion,
            String algorithmVersion,
            float[] values,
            BigDecimal[] confidenceValues,
            Map<String, Object> qualityFlags,
            boolean matchingEnabled,
            Instant createdAt,
            Instant supersededAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.assessmentVersionId = Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        this.vectorVersion = Objects.requireNonNull(vectorVersion, "vectorVersion");
        this.algorithmVersion = Objects.requireNonNull(algorithmVersion, "algorithmVersion");
        requireVector(values);
        requireConfidence(confidenceValues);
        this.values = Arrays.copyOf(values, values.length);
        this.confidenceValues = Arrays.copyOf(confidenceValues, confidenceValues.length);
        this.qualityFlags = Map.copyOf(qualityFlags);
        this.assessmentLanguage = AffinityVectorProvenance.languageFromFlags(qualityFlags).value();
        this.calibrationVersion = AffinityVectorProvenance.calibrationFromFlags(qualityFlags);
        this.matchingEnabled = matchingEnabled;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.supersededAt = supersededAt;
    }

    private static void requireVector(float[] values) {
        Objects.requireNonNull(values, "values");
        if (values.length != 32) {
            throw new IllegalArgumentException("values must contain exactly 32 dimensions");
        }
        for (float value : values) {
            if (!Float.isFinite(value) || value < -1.0f || value > 1.0f) {
                throw new IllegalArgumentException("vector values must be finite and between -1 and 1");
            }
        }
    }

    private static void requireConfidence(BigDecimal[] confidenceValues) {
        Objects.requireNonNull(confidenceValues, "confidenceValues");
        if (confidenceValues.length != 32) {
            throw new IllegalArgumentException("confidenceValues must contain exactly 32 values");
        }
        for (BigDecimal confidence : confidenceValues) {
            Objects.requireNonNull(confidence, "confidence value");
            if (confidence.compareTo(BigDecimal.ZERO) < 0 || confidence.compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("confidence values must be between 0 and 1");
            }
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getAssessmentVersionId() {
        return assessmentVersionId;
    }

    public String getVectorVersion() {
        return vectorVersion;
    }

    public String getAlgorithmVersion() {
        return algorithmVersion;
    }

    public String getAssessmentLanguage() {
        return assessmentLanguage;
    }

    public String getCalibrationVersion() {
        return calibrationVersion;
    }

    public float[] getValues() {
        return Arrays.copyOf(values, values.length);
    }

    public BigDecimal[] getConfidenceValues() {
        return Arrays.copyOf(confidenceValues, confidenceValues.length);
    }

    public Map<String, Object> getQualityFlags() {
        return Map.copyOf(qualityFlags);
    }

    public boolean isMatchingEnabled() {
        return matchingEnabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSupersededAt() {
        return supersededAt;
    }
}
