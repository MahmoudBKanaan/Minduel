package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import org.hibernate.annotations.Immutable;

/** Internal assessment weighting entity; weights are never exposed in participant APIs. */
@Entity
@Immutable
@Table(name = "item_weight", schema = "minduel")
public class ItemWeightEntity {
    @EmbeddedId
    private ItemWeightId id;

    @Column(name = "weight", nullable = false, updatable = false, precision = 8, scale = 6)
    private BigDecimal weight;

    protected ItemWeightEntity() {}

    public ItemWeightEntity(ItemWeightId id, BigDecimal weight) {
        this.id = Objects.requireNonNull(id, "id");
        this.weight = Objects.requireNonNull(weight, "weight");
    }

    public ItemWeightId getId() {
        return id;
    }

    public BigDecimal getWeight() {
        return weight;
    }
}
