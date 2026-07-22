package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class ItemWeightId implements Serializable {
    @Column(name = "assessment_item_id", nullable = false, updatable = false)
    private UUID assessmentItemId;

    @Column(name = "dimension_id", nullable = false, updatable = false)
    private short dimensionId;

    protected ItemWeightId() {}

    public ItemWeightId(UUID assessmentItemId, short dimensionId) {
        this.assessmentItemId = Objects.requireNonNull(assessmentItemId, "assessmentItemId");
        this.dimensionId = dimensionId;
    }

    public UUID getAssessmentItemId() {
        return assessmentItemId;
    }

    public short getDimensionId() {
        return dimensionId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ItemWeightId that)) {
            return false;
        }
        return dimensionId == that.dimensionId && assessmentItemId.equals(that.assessmentItemId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(assessmentItemId, dimensionId);
    }
}
