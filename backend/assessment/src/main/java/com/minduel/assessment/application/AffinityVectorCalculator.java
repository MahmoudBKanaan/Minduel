package com.minduel.assessment.application;

import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorCalculationInput;
import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import com.minduel.assessment.domain.VectorPrecision;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Deterministic Affinity Vector calculation (KB §10.4). For each dimension k over answered items i:
 *
 * <pre>
 *   numerator_k   = Σ (w_i,k × s_i)
 *   denominator_k = Σ |w_i,k|
 *   raw_k         = numerator_k / denominator_k
 *   vector_k      = clamp(raw_k, -1, +1)
 * </pre>
 *
 * Intermediate arithmetic uses {@link MathContext#DECIMAL64}; persisted components are rounded to six
 * decimals with HALF_EVEN ({@link VectorPrecision}). When {@code denominator_k == 0}, {@code
 * vector_k = 0}. Non-diagnostic.
 */
@Service
public class AffinityVectorCalculator {
    public static final int DIMENSIONS = AffinityVector32.DIMENSION_COUNT;
    private static final MathContext MC = VectorPrecision.INTERMEDIATE;
    private static final BigDecimal MIN = BigDecimal.ONE.negate();
    private static final BigDecimal MAX = BigDecimal.ONE;

    /**
     * Calculates the 32-dimensional affinity vector from a version-scoped calculation input.
     */
    public AffinityVector32 calculate(VectorCalculationInput input) {
        Objects.requireNonNull(input, "input");
        List<BigDecimal> values = new ArrayList<>(DIMENSIONS);
        for (short dimensionId = 1; dimensionId <= DIMENSIONS; dimensionId++) {
            values.add(calculateDimension(input, dimensionId));
        }
        return AffinityVector32.of(values);
    }

    /**
     * Dimension k: numerator Σ(w×s), denominator Σ|w|, raw = num/den, clamp [-1,1]; 0 if den is 0.
     */
    public BigDecimal calculateDimension(VectorCalculationInput input, short dimensionId) {
        Objects.requireNonNull(input, "input");
        if (dimensionId < 1 || dimensionId > DIMENSIONS) {
            throw new IllegalArgumentException("dimensionId must be between 1 and 32");
        }
        BigDecimal numerator = BigDecimal.ZERO;
        BigDecimal denominator = BigDecimal.ZERO;
        for (OrderedResponse response : input.orderedResponses()) {
            BigDecimal weight = weightForDimension(input, response.itemId(), dimensionId);
            if (weight.signum() == 0) {
                // Zero weight contributes nothing to num or den.
                continue;
            }
            BigDecimal s = BigDecimal.valueOf(response.answer());
            numerator = numerator.add(weight.multiply(s, MC), MC);
            denominator = denominator.add(weight.abs(), MC);
        }
        if (denominator.signum() == 0) {
            return VectorPrecision.zeroPersisted();
        }
        BigDecimal raw = numerator.divide(denominator, MC);
        return VectorPrecision.toPersisted(clamp(raw));
    }

    private static BigDecimal weightForDimension(
            VectorCalculationInput input, java.util.UUID itemId, short dimensionId) {
        List<ItemWeight> rows = input.weightsByItemId().getOrDefault(itemId, List.of());
        for (ItemWeight row : rows) {
            if (row.dimensionId() == dimensionId) {
                return row.weight();
            }
        }
        return BigDecimal.ZERO;
    }

    private static BigDecimal clamp(BigDecimal value) {
        if (value.compareTo(MIN) < 0) {
            return MIN;
        }
        if (value.compareTo(MAX) > 0) {
            return MAX;
        }
        return value;
    }
}
