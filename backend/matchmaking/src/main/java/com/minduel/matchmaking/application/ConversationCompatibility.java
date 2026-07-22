package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * Conversation preference compatibility (KB §10.2 / §11.3).
 *
 * <p>Evaluates only non-protected conversation-style and session-preference dimensions:
 *
 * <ul>
 *   <li>6 — turn-taking preference
 *   <li>7 — directness
 *   <li>8 — debate comfort
 *   <li>11 — listening emphasis
 *   <li>31 — session intensity
 *   <li>32 — session depth
 * </ul>
 *
 * <p>Does not use protected attributes or proxy demographic signals. Values/topic axes and interest
 * family dimensions are excluded from this component (interests use {@link InterestSimilarity}).
 */
public final class ConversationCompatibility {
    /** 1-based dimension IDs used for conversation preference compatibility. */
    public static final List<Integer> CONVERSATION_DIMENSIONS =
            List.of(6, 7, 8, 11, 31, 32);

    public static final int VECTOR_DIMENSION_COUNT = 32;
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int RESULT_SCALE = 6;
    public static final RoundingMode RESULT_ROUNDING = RoundingMode.HALF_EVEN;

    private static final BigDecimal MIN = BigDecimal.ONE.negate();
    private static final BigDecimal MAX = BigDecimal.ONE;

    private ConversationCompatibility() {}

    /**
     * Mean absolute-compatibility on conversation dimensions, mapped to {@code [0, 1]}.
     *
     * <p>For each dimension, contribution is {@code 1 - |A_k - B_k| / 2} (identical → 1, opposite →
     * 0). The result is the average across the six conversation dimensions.
     *
     * @param valuesA full 32-d affinity values for A
     * @param valuesB full 32-d affinity values for B
     */
    public static BigDecimal compute(BigDecimal[] valuesA, BigDecimal[] valuesB) {
        requireFullVector(valuesA, "valuesA");
        requireFullVector(valuesB, "valuesB");

        BigDecimal sum = BigDecimal.ZERO;
        for (int dim : CONVERSATION_DIMENSIONS) {
            int idx = dim - 1;
            BigDecimal diff = valuesA[idx].subtract(valuesB[idx], MATH).abs();
            // |A-B| ∈ [0, 2] → compatibility ∈ [0, 1]
            BigDecimal component = BigDecimal.ONE.subtract(
                    diff.divide(BigDecimal.valueOf(2), MATH), MATH);
            if (component.compareTo(BigDecimal.ZERO) < 0) {
                component = BigDecimal.ZERO;
            } else if (component.compareTo(BigDecimal.ONE) > 0) {
                component = BigDecimal.ONE;
            }
            sum = sum.add(component, MATH);
        }

        return sum.divide(BigDecimal.valueOf(CONVERSATION_DIMENSIONS.size()), MATH)
                .setScale(RESULT_SCALE, RESULT_ROUNDING);
    }

    public static boolean isConversationDimension(int dimensionId1Based) {
        return CONVERSATION_DIMENSIONS.contains(dimensionId1Based);
    }

    /** Guard: component API must never accept nationality/ethnicity/location inputs. */
    public static List<Integer> conversationDimensions() {
        return CONVERSATION_DIMENSIONS;
    }

    private static void requireFullVector(BigDecimal[] values, String name) {
        Objects.requireNonNull(values, name);
        if (values.length != VECTOR_DIMENSION_COUNT) {
            throw new IllegalArgumentException(name + " must have length " + VECTOR_DIMENSION_COUNT);
        }
        for (int i = 0; i < VECTOR_DIMENSION_COUNT; i++) {
            BigDecimal v = Objects.requireNonNull(values[i], name + "[" + i + "]");
            if (v.compareTo(MIN) < 0 || v.compareTo(MAX) > 0) {
                throw new IllegalArgumentException(name + "[" + i + "] out of range");
            }
        }
    }
}
