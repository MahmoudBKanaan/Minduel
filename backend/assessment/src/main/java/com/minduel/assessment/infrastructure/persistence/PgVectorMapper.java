package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.VectorPrecision;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts 32 Affinity Vector dimension values to and from PostgreSQL {@code vector(32)}
 * representations using documented six-decimal HALF_EVEN precision (KB §10.4 /
 * {@code docs/architecture/vector-precision.md}).
 *
 * <p>Wire formats:
 *
 * <ul>
 *   <li>float[32] for Hibernate {@code SqlTypes.VECTOR} / pgvector bindings
 *   <li>literal {@code [v1,v2,...,v32]} with each component formatted to 6 decimal places
 * </ul>
 */
public final class PgVectorMapper {
    public static final int DIMENSION_COUNT = 32;
    public static final int DECIMAL_SCALE = VectorPrecision.PERSISTED_SCALE;

    private static final BigDecimal MIN = BigDecimal.ONE.negate();
    private static final BigDecimal MAX = BigDecimal.ONE;
    private static final Pattern LITERAL =
            Pattern.compile("^\\[(.+)]$");

    private PgVectorMapper() {}

    /** Domain → float[32] for pgvector column binding. */
    public static float[] toFloatArray(AffinityVector32 vector) {
        Objects.requireNonNull(vector, "vector");
        return toFloatArray(vector.asList());
    }

    public static float[] toFloatArray(List<BigDecimal> values) {
        BigDecimal[] normalized = normalize(values);
        float[] out = new float[DIMENSION_COUNT];
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            out[i] = normalized[i].floatValue();
        }
        return out;
    }

    public static float[] toFloatArray(BigDecimal[] values) {
        Objects.requireNonNull(values, "values");
        return toFloatArray(Arrays.asList(values));
    }

    /** float[32] / pgvector → domain with six-decimal scale. */
    public static AffinityVector32 toAffinityVector32(float[] values) {
        return AffinityVector32.of(toBigDecimals(values));
    }

    public static BigDecimal[] toBigDecimals(float[] values) {
        Objects.requireNonNull(values, "values");
        if (values.length != DIMENSION_COUNT) {
            throw new IllegalArgumentException("pgvector must contain exactly 32 dimensions");
        }
        BigDecimal[] out = new BigDecimal[DIMENSION_COUNT];
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            float v = values[i];
            if (!Float.isFinite(v)) {
                throw new IllegalArgumentException("pgvector values must be finite");
            }
            BigDecimal decimal = VectorPrecision.toPersisted(BigDecimal.valueOf(v));
            requireRange(decimal, i + 1);
            out[i] = decimal;
        }
        return out;
    }

    public static BigDecimal[] toBigDecimals(AffinityVector32 vector) {
        Objects.requireNonNull(vector, "vector");
        return vector.toArray();
    }

    /**
     * Formats a pgvector text literal: {@code [0.000000,1.000000,...]} with six fractional digits.
     */
    public static String toPgVectorLiteral(AffinityVector32 vector) {
        return toPgVectorLiteral(vector.asList());
    }

    public static String toPgVectorLiteral(List<BigDecimal> values) {
        BigDecimal[] normalized = normalize(values);
        StringBuilder sb = new StringBuilder(DIMENSION_COUNT * 12);
        sb.append('[');
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(normalized[i].toPlainString());
        }
        sb.append(']');
        return sb.toString();
    }

    public static String toPgVectorLiteral(float[] values) {
        return toPgVectorLiteral(Arrays.asList(toBigDecimals(values)));
    }

    /** Parses a pgvector text literal into six-decimal BigDecimals. */
    public static BigDecimal[] fromPgVectorLiteral(String literal) {
        Objects.requireNonNull(literal, "literal");
        String trimmed = literal.strip();
        Matcher matcher = LITERAL.matcher(trimmed);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("invalid pgvector literal");
        }
        String body = matcher.group(1).strip();
        if (body.isEmpty()) {
            throw new IllegalArgumentException("pgvector literal must contain 32 values");
        }
        String[] parts = body.split(",");
        if (parts.length != DIMENSION_COUNT) {
            throw new IllegalArgumentException("pgvector literal must contain exactly 32 values");
        }
        BigDecimal[] out = new BigDecimal[DIMENSION_COUNT];
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            try {
                BigDecimal value = VectorPrecision.toPersisted(new BigDecimal(parts[i].strip()));
                requireRange(value, i + 1);
                out[i] = value;
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("invalid pgvector component at index " + i, ex);
            }
        }
        return out;
    }

    public static AffinityVector32 fromPgVectorLiteralToVector(String literal) {
        return AffinityVector32.of(fromPgVectorLiteral(literal));
    }

    private static BigDecimal[] normalize(List<BigDecimal> values) {
        Objects.requireNonNull(values, "values");
        if (values.size() != DIMENSION_COUNT) {
            throw new IllegalArgumentException("exactly 32 values required");
        }
        BigDecimal[] out = new BigDecimal[DIMENSION_COUNT];
        for (int i = 0; i < DIMENSION_COUNT; i++) {
            BigDecimal raw = Objects.requireNonNull(values.get(i), "values[" + i + "]");
            BigDecimal scaled = VectorPrecision.toPersisted(raw);
            requireRange(scaled, i + 1);
            out[i] = scaled;
        }
        return out;
    }

    private static void requireRange(BigDecimal value, int dimensionId) {
        if (value.compareTo(MIN) < 0 || value.compareTo(MAX) > 0) {
            throw new IllegalArgumentException(
                    "dimension " + dimensionId + " must be between -1 and 1 (six-decimal precision)");
        }
    }

    /** Utility for tests/docs: six-decimal plain string for one component. */
    public static String formatComponent(BigDecimal value) {
        Objects.requireNonNull(value, "value");
        return VectorPrecision.toPersisted(value).toPlainString();
    }

    public static List<BigDecimal> asList(BigDecimal[] values) {
        Objects.requireNonNull(values, "values");
        List<BigDecimal> list = new ArrayList<>(values.length);
        list.addAll(Arrays.asList(values));
        return List.copyOf(list);
    }

    static String debugDescribe(float[] values) {
        return String.format(Locale.ROOT, "vector(%d)=%s", values.length, toPgVectorLiteral(values));
    }
}
