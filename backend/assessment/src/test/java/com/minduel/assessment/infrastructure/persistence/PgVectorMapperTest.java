package com.minduel.assessment.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.domain.AffinityVector32;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

final class PgVectorMapperTest {

    @Test
    void convertsBigDecimalsToFloatArrayWithSixDecimalPrecision() {
        List<BigDecimal> source = ramp();
        float[] floats = PgVectorMapper.toFloatArray(source);
        assertEquals(32, floats.length);
        assertEquals(0.0f, floats[0], 1e-6f);
        assertEquals(1.0f, floats[31], 1e-6f);

        BigDecimal[] roundTrip = PgVectorMapper.toBigDecimals(floats);
        assertEquals(32, roundTrip.length);
        assertEquals(0, new BigDecimal("0.000000").compareTo(roundTrip[0]));
        assertEquals(PgVectorMapper.DECIMAL_SCALE, roundTrip[15].scale());
    }

    @Test
    void convertsAffinityVector32RoundTrip() {
        AffinityVector32 original = AffinityVector32.of(ramp());
        float[] floats = PgVectorMapper.toFloatArray(original);
        AffinityVector32 restored = PgVectorMapper.toAffinityVector32(floats);
        for (int d = 1; d <= 32; d++) {
            assertEquals(0, original.valueAt(d).compareTo(restored.valueAt(d)), "dim " + d);
        }
    }

    @Test
    void formatsAndParsesPgVectorLiteralWithSixDecimals() {
        AffinityVector32 vector = AffinityVector32.of(boundary());
        String literal = PgVectorMapper.toPgVectorLiteral(vector);
        assertTrue(literal.startsWith("["));
        assertTrue(literal.endsWith("]"));
        assertTrue(literal.contains("-1.000000"));
        assertTrue(literal.contains("1.000000"));
        assertEquals(32, literal.split(",").length);

        BigDecimal[] parsed = PgVectorMapper.fromPgVectorLiteral(literal);
        assertEquals(0, new BigDecimal("-1.000000").compareTo(parsed[0]));
        assertEquals(0, new BigDecimal("1.000000").compareTo(parsed[31]));
        AffinityVector32 restored = PgVectorMapper.fromPgVectorLiteralToVector(literal);
        assertEquals(0, vector.valueAt(1).compareTo(restored.valueAt(1)));
    }

    @Test
    void formatComponentUsesSixDecimalPlacesHalfEven() {
        assertEquals("0.123457", PgVectorMapper.formatComponent(new BigDecimal("0.1234567")));
        assertEquals("0.123456", PgVectorMapper.formatComponent(new BigDecimal("0.1234565")));
        assertEquals("-1.000000", PgVectorMapper.formatComponent(BigDecimal.ONE.negate()));
    }

    @Test
    void rejectsWrongLengthAndOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> PgVectorMapper.toFloatArray(List.of(BigDecimal.ONE)));
        float[] wrong = new float[16];
        assertThrows(IllegalArgumentException.class, () -> PgVectorMapper.toBigDecimals(wrong));

        List<BigDecimal> high = zeros();
        high.set(0, new BigDecimal("1.000001"));
        assertThrows(IllegalArgumentException.class, () -> PgVectorMapper.toFloatArray(high));

        float[] nan = new float[32];
        nan[0] = Float.NaN;
        assertThrows(IllegalArgumentException.class, () -> PgVectorMapper.toBigDecimals(nan));
    }

    @Test
    void rejectsInvalidLiterals() {
        assertThrows(IllegalArgumentException.class, () -> PgVectorMapper.fromPgVectorLiteral("not-a-vector"));
        assertThrows(IllegalArgumentException.class, () -> PgVectorMapper.fromPgVectorLiteral("[1,2,3]"));
        assertThrows(
                IllegalArgumentException.class,
                () -> PgVectorMapper.fromPgVectorLiteral(
                        PgVectorMapper.toPgVectorLiteral(zeros()).replace("0.000000", "x")));
    }

    @Test
    void floatArrayRoundTripPreservesDocumentedPrecisionBand() {
        List<BigDecimal> source = zeros();
        source.set(0, new BigDecimal("0.123456"));
        source.set(1, new BigDecimal("-0.654321"));
        float[] floats = PgVectorMapper.toFloatArray(source);
        BigDecimal[] back = PgVectorMapper.toBigDecimals(floats);
        assertEquals(0, new BigDecimal("0.123456").compareTo(back[0]));
        assertEquals(
                0,
                new BigDecimal("-0.654321")
                        .compareTo(com.minduel.assessment.domain.VectorPrecision.toPersisted(back[1])));
        assertArrayEquals(floats, PgVectorMapper.toFloatArray(back));
    }

    private static List<BigDecimal> zeros() {
        List<BigDecimal> values = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            values.add(BigDecimal.ZERO);
        }
        return values;
    }

    private static List<BigDecimal> ramp() {
        List<BigDecimal> values = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            values.add(com.minduel.assessment.domain.VectorPrecision.toPersisted(BigDecimal.valueOf(i / 31.0)));
        }
        return values;
    }

    private static List<BigDecimal> boundary() {
        List<BigDecimal> values = zeros();
        values.set(0, BigDecimal.ONE.negate());
        values.set(31, BigDecimal.ONE);
        return values;
    }
}
