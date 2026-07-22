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

/** Internal competition-vector persistence mapping; never an API contract. */
@Entity
@Immutable
@Table(name = "competition_vector", schema = "minduel")
public class CompetitionVectorEntity {
    @Id
    @Column(name = "competition_version_id", nullable = false, updatable = false)
    private UUID competitionVersionId;

    @JdbcTypeCode(SqlTypes.VECTOR)
    @Column(name = "values", nullable = false, updatable = false, columnDefinition = "vector(32)")
    private float[] values;

    @Column(name = "algorithm_version", nullable = false, updatable = false, length = 40)
    private String algorithmVersion;

    protected CompetitionVectorEntity() {}

    public CompetitionVectorEntity(UUID competitionVersionId, float[] values, String algorithmVersion) {
        this.competitionVersionId = Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        Objects.requireNonNull(values, "values");
        if (values.length != 32) {
            throw new IllegalArgumentException("values must contain exactly 32 dimensions");
        }
        this.values = Arrays.copyOf(values, values.length);
        this.algorithmVersion = Objects.requireNonNull(algorithmVersion, "algorithmVersion");
    }

    public UUID getCompetitionVersionId() {
        return competitionVersionId;
    }

    public float[] getValues() {
        return Arrays.copyOf(values, values.length);
    }

    public String getAlgorithmVersion() {
        return algorithmVersion;
    }
}
