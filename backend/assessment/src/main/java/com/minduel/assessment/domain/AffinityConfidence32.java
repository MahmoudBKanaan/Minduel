package com.minduel.assessment.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Exactly 32 immutable per-dimension confidence coefficients (KB §10.5). Each value is in
 * {@code [0, 1]}; indexed by dimension ID 1–32. Non-diagnostic. Persisted scale is six decimals with
 * HALF_EVEN ({@link VectorPrecision}).
 */
public final class AffinityConfidence32 {
    public static final int DIMENSION_COUNT = 32;
    public static final short MIN_DIMENSION_ID = 1;
    public static final short MAX_DIMENSION_ID = 32;
    /** @deprecated use {@link VectorPrecision#PERSISTED_SCALE} */
    public static final int DECIMAL_SCALE = VectorPrecision.PERSISTED_SCALE;

    private static final BigDecimal MIN = BigDecimal.ZERO;
    private static final BigDecimal MAX = BigDecimal.ONE;

    private final BigDecimal[] values;

    private AffinityConfidence32(BigDecimal[] values) {
        this.values = values;
    }

    public static AffinityConfidence32 of(List<BigDecimal> values) {
        Objects.requireNonNull(values, "values");
        return of(values.toArray(BigDecimal[]::new));
    }

    public static AffinityConfidence32 of(BigDecimal... values) {
        Objects.requireNonNull(values, "values");
        if (values.length != DIMENSION_COUNT) {
            throw new IllegalArgumentException("AffinityConfidence32 requires exactly 32 values");
        }
        BigDecimal[] copy = new BigDecimal[DIMENSION_COUNT];
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            copy[i] = normalizeValue(values[i], i + 1);
        }
        return new AffinityConfidence32(copy);
    }

    public static AffinityConfidence32 zeros() {
        BigDecimal[] z = new BigDecimal[DIMENSION_COUNT];
        Arrays.fill(z, VectorPrecision.zeroPersisted());
        return new AffinityConfidence32(z);
    }

    public static AffinityConfidence32 ones() {
        BigDecimal[] z = new BigDecimal[DIMENSION_COUNT];
        Arrays.fill(z, VectorPrecision.onePersisted());
        return new AffinityConfidence32(z);
    }

    /** Dimension ID is 1-based (KB ordered dimensions 1–32). */
    public BigDecimal valueAt(short dimensionId) {
        requireDimensionId(dimensionId);
        return values[dimensionId - 1];
    }

    public BigDecimal valueAt(int dimensionId) {
        if (dimensionId < MIN_DIMENSION_ID || dimensionId > MAX_DIMENSION_ID) {
            throw new IllegalArgumentException("dimensionId must be between 1 and 32");
        }
        return values[dimensionId - 1];
    }

    /** Defensive copy of all 32 values in dimension order 1…32. */
    public List<BigDecimal> asList() {
        List<BigDecimal> list = new ArrayList<>(DIMENSION_COUNT);
        for (BigDecimal value : values) {
            list.add(value);
        }
        return List.copyOf(list);
    }

    public BigDecimal[] toArray() {
        return Arrays.copyOf(values, values.length);
    }

    public int size() {
        return DIMENSION_COUNT;
    }

    private static BigDecimal normalizeValue(BigDecimal raw, int dimensionId) {
        Objects.requireNonNull(raw, "values[" + (dimensionId - 1) + "]");
        if (raw.compareTo(MIN) < 0 || raw.compareTo(MAX) > 0) {
            throw new IllegalArgumentException(
                    "dimension " + dimensionId + " confidence must be between 0 and 1");
        }
        return VectorPrecision.toPersisted(raw);
    }

    private static void requireDimensionId(short dimensionId) {
        if (dimensionId < MIN_DIMENSION_ID || dimensionId > MAX_DIMENSION_ID) {
            throw new IllegalArgumentException("dimensionId must be between 1 and 32");
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AffinityConfidence32 that)) {
            return false;
        }
        return Arrays.equals(values, that.values);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        return "AffinityConfidence32" + Arrays.toString(values);
    }
}
