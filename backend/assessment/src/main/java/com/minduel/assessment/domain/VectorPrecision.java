package com.minduel.assessment.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Normative affinity arithmetic precision (KB §10.4 / product vector-dimensions). Intermediate
 * operations use {@link MathContext#DECIMAL64}; values persisted for vector and confidence use scale
 * 6 with {@link RoundingMode#HALF_EVEN}. See {@code docs/architecture/vector-precision.md}.
 */
public final class VectorPrecision {
    /** Intermediate calculation context: IEEE 754 decimal64 (precision 16, HALF_EVEN). */
    public static final MathContext INTERMEDIATE = MathContext.DECIMAL64;

    /** Persisted fractional digits for vector components and confidence coefficients. */
    public static final int PERSISTED_SCALE = 6;

    /** Rounding mode for persisted vector/confidence values. */
    public static final RoundingMode PERSISTED_ROUNDING = RoundingMode.HALF_EVEN;

    private VectorPrecision() {}

    /** Rounds a value for persistence (vector or confidence) to six decimal places, HALF_EVEN. */
    public static BigDecimal toPersisted(BigDecimal value) {
        Objects.requireNonNull(value, "value");
        return value.setScale(PERSISTED_SCALE, PERSISTED_ROUNDING);
    }

    public static BigDecimal zeroPersisted() {
        return BigDecimal.ZERO.setScale(PERSISTED_SCALE, PERSISTED_ROUNDING);
    }

    public static BigDecimal onePersisted() {
        return BigDecimal.ONE.setScale(PERSISTED_SCALE, PERSISTED_ROUNDING);
    }
}
