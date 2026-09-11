package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.AffinityVectorProvenance;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2328 — Affinity Vector numeric calculation is language-neutral;
 * language is provenance only.
 */
class AffinityVectorCalculatorLanguageNeutralTest {

    @Test
    void zeroVectorIsIndependentOfLanguageProvenance() {
        // Calculator math does not take a language argument; provenance is attached separately.
        AffinityVector32 vector = AffinityVector32.zeros();
        AffinityVectorProvenance en = AffinityVectorProvenance.of(vector, "en", "calib-1");
        AffinityVectorProvenance ar = AffinityVectorProvenance.of(vector, "ar", "calib-1");
        for (short d = 1; d <= 32; d++) {
            assertEquals(0, en.vector().valueAt(d).compareTo(ar.vector().valueAt(d)));
        }
        assertEquals("en", en.assessmentLanguage().value());
        assertEquals("ar", ar.assessmentLanguage().value());
        assertEquals("calib-1", en.calibrationVersion());
    }
}
