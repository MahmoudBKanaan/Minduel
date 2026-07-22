package com.minduel.catalogue.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal question-affinity target mapping; never return this persistence entity from an API. */
@Entity
@Immutable
@Table(name = "question_affinity_target", schema = "minduel")
public class QuestionAffinityTargetEntity {
    @Id
    @Column(name = "question_version_id", nullable = false, updatable = false)
    private UUID questionVersionId;

    @JdbcTypeCode(SqlTypes.VECTOR)
    @Column(name = "values", updatable = false, columnDefinition = "vector(32)")
    private float[] values;

    @Column(name = "neutral", nullable = false, updatable = false)
    private boolean neutral;

    @Column(name = "algorithm_version", nullable = false, updatable = false, length = 40)
    private String algorithmVersion;

    protected QuestionAffinityTargetEntity() {}

    public QuestionAffinityTargetEntity(
            UUID questionVersionId, float[] values, boolean neutral, String algorithmVersion) {
        this.questionVersionId = Objects.requireNonNull(questionVersionId, "questionVersionId");
        if (neutral && values != null) {
            throw new IllegalArgumentException("neutral target must not contain vector values");
        }
        if (!neutral && (values == null || values.length != 32)) {
            throw new IllegalArgumentException("non-neutral target requires exactly 32 values");
        }
        this.values = values == null ? null : Arrays.copyOf(values, values.length);
        this.neutral = neutral;
        this.algorithmVersion = Objects.requireNonNull(algorithmVersion, "algorithmVersion");
    }

    public UUID getQuestionVersionId() {
        return questionVersionId;
    }

    public float[] getValues() {
        return values == null ? null : Arrays.copyOf(values, values.length);
    }

    public boolean isNeutral() {
        return neutral;
    }

    public String getAlgorithmVersion() {
        return algorithmVersion;
    }
}
