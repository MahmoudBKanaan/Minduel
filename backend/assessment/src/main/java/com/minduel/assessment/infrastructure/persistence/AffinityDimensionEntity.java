package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import org.hibernate.annotations.Immutable;

/** Internal dimension catalogue entity; API models are separate records. */
@Entity
@Immutable
@Table(name = "affinity_dimension", schema = "minduel")
public class AffinityDimensionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private short id;

    @Column(name = "stable_key", nullable = false, updatable = false, unique = true, length = 80)
    private String stableKey;

    @Column(name = "group_key", nullable = false, updatable = false, length = 40)
    private String groupKey;

    @Column(name = "low_pole_key", nullable = false, updatable = false, length = 120)
    private String lowPoleKey;

    @Column(name = "high_pole_key", nullable = false, updatable = false, length = 120)
    private String highPoleKey;

    @Column(name = "version", nullable = false, updatable = false)
    private int version;

    protected AffinityDimensionEntity() {}

    public AffinityDimensionEntity(
            short id,
            String stableKey,
            String groupKey,
            String lowPoleKey,
            String highPoleKey,
            int version) {
        this.id = id;
        this.stableKey = Objects.requireNonNull(stableKey, "stableKey");
        this.groupKey = Objects.requireNonNull(groupKey, "groupKey");
        this.lowPoleKey = Objects.requireNonNull(lowPoleKey, "lowPoleKey");
        this.highPoleKey = Objects.requireNonNull(highPoleKey, "highPoleKey");
        this.version = version;
    }

    public short getId() {
        return id;
    }

    public String getStableKey() {
        return stableKey;
    }

    public String getGroupKey() {
        return groupKey;
    }

    public String getLowPoleKey() {
        return lowPoleKey;
    }

    public String getHighPoleKey() {
        return highPoleKey;
    }

    public int getVersion() {
        return version;
    }
}
