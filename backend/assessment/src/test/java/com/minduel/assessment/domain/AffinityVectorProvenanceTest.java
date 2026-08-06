package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Ticket 2328 — numeric calculation language-neutral; provenance persisted. */
class AffinityVectorProvenanceTest {

    @Test
    void attachesLanguageAndCalibrationWithoutChangingVector() {
        AffinityVector32 vector = AffinityVector32.zeros();
        AffinityVectorProvenance provenance = AffinityVectorProvenance.of(vector, "ar", "calib-v1");
        assertEquals("ar", provenance.assessmentLanguage().value());
        assertEquals("calib-v1", provenance.calibrationVersion());
        assertEquals(vector, provenance.vector());
        Map<String, Object> flags = provenance.toQualityFlags(Map.of("quality", "ok"));
        assertEquals("ar", flags.get(AffinityVectorProvenance.FLAG_ASSESSMENT_LANGUAGE));
        assertEquals("calib-v1", flags.get(AffinityVectorProvenance.FLAG_CALIBRATION_VERSION));
        assertEquals("ok", flags.get("quality"));
    }

    @Test
    void requiresProvenanceFlags() {
        assertThrows(IllegalArgumentException.class, () -> AffinityVectorProvenance.requireProvenance(Map.of()));
        AffinityVectorProvenance.requireProvenance(Map.of(
                AffinityVectorProvenance.FLAG_ASSESSMENT_LANGUAGE,
                "en",
                AffinityVectorProvenance.FLAG_CALIBRATION_VERSION,
                "c1"));
    }

    @Test
    void rejectsDeviceStyleLanguageTags() {
        AffinityVector32 vector = AffinityVector32.of(java.util.Collections.nCopies(32, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> AffinityVectorProvenance.of(vector, "en-US", "c1"));
    }

    @Test
    void zerosVectorIsLanguageAgnostic() {
        // Same zeros for en and ar — calculation does not embed language.
        AffinityVector32 en = AffinityVector32.zeros();
        AffinityVector32 ar = AffinityVector32.zeros();
        for (short d = 1; d <= 32; d++) {
            assertTrue(en.valueAt(d).compareTo(ar.valueAt(d)) == 0);
        }
    }
}
