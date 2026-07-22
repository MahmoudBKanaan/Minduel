package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Internal assessment consistency metadata; never expose it from an API. */
@Entity
@Immutable
@Table(name = "consistency_pair", schema = "minduel")
public class ConsistencyPairEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "assessment_version_id", nullable = false, updatable = false)
    private UUID assessmentVersionId;

    @Column(name = "first_item_id", nullable = false, updatable = false)
    private UUID firstItemId;

    @Column(name = "second_item_id", nullable = false, updatable = false)
    private UUID secondItemId;

    @Column(name = "relation", nullable = false, updatable = false, length = 20)
    private String relation;

    @Column(name = "weight", nullable = false, updatable = false, precision = 6, scale = 5)
    private BigDecimal weight;

    protected ConsistencyPairEntity() {}

    public ConsistencyPairEntity(
            UUID id,
            UUID assessmentVersionId,
            UUID firstItemId,
            UUID secondItemId,
            String relation,
            BigDecimal weight) {
        this.id = Objects.requireNonNull(id, "id");
        this.assessmentVersionId = Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        this.firstItemId = Objects.requireNonNull(firstItemId, "firstItemId");
        this.secondItemId = Objects.requireNonNull(secondItemId, "secondItemId");
        this.relation = Objects.requireNonNull(relation, "relation");
        this.weight = Objects.requireNonNull(weight, "weight");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAssessmentVersionId() {
        return assessmentVersionId;
    }

    public UUID getFirstItemId() {
        return firstItemId;
    }

    public UUID getSecondItemId() {
        return secondItemId;
    }

    public String getRelation() {
        return relation;
    }

    public BigDecimal getWeight() {
        return weight;
    }
}
