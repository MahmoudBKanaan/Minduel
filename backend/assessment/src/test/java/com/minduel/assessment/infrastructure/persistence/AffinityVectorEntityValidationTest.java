package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AffinityVectorEntityValidationTest {
    @Test
    void acceptsExactlyThirtyTwoBoundedVectorAndConfidenceValues() {
        float[] values = new float[32];
        values[0] = -1.0f;
        values[31] = 1.0f;
        BigDecimal[] confidence = confidence("0.500000");

        AffinityVectorEntity entity = entity(values, confidence);

        values[0] = 0.0f;
        confidence[0] = BigDecimal.ZERO;
        assertThat(entity.getValues()[0]).isEqualTo(-1.0f);
        assertThat(entity.getConfidenceValues()[0]).isEqualByComparingTo("0.500000");
        assertThat(entity.getAssessmentLanguage()).isEqualTo("ar");
        assertThat(entity.getCalibrationVersion()).isEqualTo("affinity-v1");
    }

    @Test
    void rejectsInvalidDimensionsVectorValuesAndConfidenceValues() {
        assertThatThrownBy(() -> entity(new float[31], confidence("0.500000")))
                .isInstanceOf(IllegalArgumentException.class);
        float[] outOfRange = new float[32];
        outOfRange[0] = 1.0001f;
        assertThatThrownBy(() -> entity(outOfRange, confidence("0.500000")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> entity(new float[32], confidence("1.000001")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static AffinityVectorEntity entity(float[] values, BigDecimal[] confidence) {
        return new AffinityVectorEntity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "affinity-vector-v1",
                "affinity-v1",
                values,
                confidence,
                Map.of("quality", "PASS", "assessmentLanguage", "ar", "calibrationVersion", "affinity-v1"),
                true,
                Instant.parse("2026-07-18T12:00:00Z"),
                null);
    }

    private static BigDecimal[] confidence(String value) {
        BigDecimal[] confidence = new BigDecimal[32];
        Arrays.fill(confidence, new BigDecimal(value));
        return confidence;
    }
}
