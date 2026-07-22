package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Internal item metadata entity; API item contracts remain separate. */
@Entity
@Immutable
@Table(name = "assessment_item", schema = "minduel")
public class AssessmentItemEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "assessment_version_id", nullable = false, updatable = false)
    private UUID assessmentVersionId;

    @Column(name = "stable_key", nullable = false, updatable = false, length = 80)
    private String stableKey;

    @Column(name = "ordinal", nullable = false, updatable = false)
    private int ordinal;

    @Column(name = "reverse_key", nullable = false, updatable = false)
    private boolean reverseKey;

    @Column(name = "item_quality", nullable = false, updatable = false, precision = 6, scale = 5)
    private BigDecimal itemQuality;

    @Column(name = "lifecycle", nullable = false, updatable = false, length = 20)
    private String lifecycle;

    protected AssessmentItemEntity() {}

    public AssessmentItemEntity(
            UUID id,
            UUID assessmentVersionId,
            String stableKey,
            int ordinal,
            boolean reverseKey,
            BigDecimal itemQuality,
            String lifecycle) {
        this.id = Objects.requireNonNull(id, "id");
        this.assessmentVersionId = Objects.requireNonNull(assessmentVersionId, "assessmentVersionId");
        this.stableKey = Objects.requireNonNull(stableKey, "stableKey");
        this.ordinal = ordinal;
        this.reverseKey = reverseKey;
        this.itemQuality = Objects.requireNonNull(itemQuality, "itemQuality");
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAssessmentVersionId() {
        return assessmentVersionId;
    }

    public String getStableKey() {
        return stableKey;
    }

    public int getOrdinal() {
        return ordinal;
    }

    public boolean isReverseKey() {
        return reverseKey;
    }

    public BigDecimal getItemQuality() {
        return itemQuality;
    }

    public String getLifecycle() {
        return lifecycle;
    }
}
