package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AffinitySummaryService.AffinitySummaryView;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector32;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class AffinitySummaryServiceTest {
    private AffinitySummaryService service;

    @BeforeEach
    void setUp() {
        service = new AffinitySummaryService();
    }

    @Test
    void mapsOwnVectorToNonDiagnosticEnglishBands() {
        AffinityVector32 vector = vectorWith(
                dim(1, "0.80"), // curiosity high
                dim(2, "-0.70"), // planning low
                dim(3, "0.10"), // social balanced
                dim(31, "0.90"), // intensity high
                dim(32, "-0.60")); // depth low
        AffinityConfidence32 confidence = AffinityConfidence32.ones();

        AffinitySummaryView view = service.summarize(
                UUID.randomUUID(),
                vector,
                confidence,
                GetAffinitySummaryQuery.Language.en,
                true);

        assertEquals(GetAffinitySummaryResult.ConfidenceBand.HIGH, view.confidenceBand());
        assertEquals(5, view.sections().size());
        assertTrue(view.matchingUseSuggested());
        assertEquals(AffinitySummaryService.QUALITY_NOTICE_EN, view.qualityNotice());
        assertTrue(view.qualityNotice().toLowerCase(Locale.ROOT).contains("not a medical"));
        assertFalse(AffinitySummaryService.containsProhibitedClinicalClaim(view.qualityNotice()));

        assertTrue(sectionBody(view, "OPENNESS_STYLE").contains("unfamiliar")
                || sectionBody(view, "OPENNESS_STYLE").contains("imaginative"));
        assertTrue(sectionBody(view, "PLANNING_STYLE").toLowerCase(Locale.ROOT).contains("flexibility"));
        assertTrue(sectionBody(view, "SOCIAL_ENERGY").toLowerCase(Locale.ROOT).contains("adapt"));
        assertFalse(sectionBody(view, "OPENNESS_STYLE").toLowerCase(Locale.ROOT).contains("diagnos"));
        assertFalse(sectionBody(view, "OPENNESS_STYLE").toLowerCase(Locale.ROOT).contains("opponent"));
        assertFalse(sectionBody(view, "OPENNESS_STYLE").toLowerCase(Locale.ROOT).contains("partner's vector"));
    }

    @Test
    void mapsOwnVectorToArabicBandsWithoutClinicalClaims() {
        AffinityVector32 vector = AffinityVector32.zeros();
        AffinityConfidence32 confidence = AffinityConfidence32.of(fill(new BigDecimal("0.55")));

        AffinitySummaryView view = service.summarize(
                UUID.randomUUID(),
                vector,
                confidence,
                GetAffinitySummaryQuery.Language.ar,
                false);

        assertEquals(GetAffinitySummaryResult.ConfidenceBand.MEDIUM, view.confidenceBand());
        assertEquals(AffinitySummaryService.QUALITY_NOTICE_AR, view.qualityNotice());
        assertFalse(view.matchingUseSuggested());
        assertTrue(view.sections().getFirst().title().matches(".*[\\u0600-\\u06FF].*"));
        assertTrue(view.qualityNotice().contains("ليس"));
        for (var section : view.sections()) {
            assertFalse(AffinitySummaryService.containsProhibitedClinicalClaim(section.body()));
            assertFalse(section.body().toLowerCase(Locale.ROOT).contains("diagnos"));
        }
    }

    @Test
    void confidenceBandsFromMeanConfidence() {
        assertEquals(
                GetAffinitySummaryResult.ConfidenceBand.HIGH,
                service.confidenceBand(AffinityConfidence32.ones()));
        assertEquals(
                GetAffinitySummaryResult.ConfidenceBand.MEDIUM,
                service.confidenceBand(AffinityConfidence32.of(fill(new BigDecimal("0.50")))));
        assertEquals(
                GetAffinitySummaryResult.ConfidenceBand.LOW,
                service.confidenceBand(AffinityConfidence32.of(fill(new BigDecimal("0.20")))));
    }

    @Test
    void toResultPreservesOwnerSummaryContractShape() {
        UUID vectorId = UUID.randomUUID();
        AffinitySummaryView view = service.summarize(
                vectorId,
                AffinityVector32.zeros(),
                AffinityConfidence32.ones(),
                GetAffinitySummaryQuery.Language.en,
                true);
        GetAffinitySummaryResult result = service.toResult(view, null);
        assertEquals(vectorId, result.vectorVersionId());
        assertEquals(view.sections().size(), result.summarySections().size());
        assertEquals(GetAffinitySummaryResult.ConfidenceBand.HIGH, result.confidenceBand());
        assertTrue(result.matchingUse());
        assertFalse(result.qualityNotice().isBlank());
    }

    @Test
    void neverExposesRawDimensionValuesInSectionBodies() {
        List<BigDecimal> values = fill(BigDecimal.ZERO);
        values.set(0, new BigDecimal("0.123456"));
        AffinitySummaryView view = service.summarize(
                UUID.randomUUID(),
                AffinityVector32.of(values),
                AffinityConfidence32.ones(),
                GetAffinitySummaryQuery.Language.en,
                false);
        for (var section : view.sections()) {
            assertFalse(section.body().contains("0.123456"));
            assertFalse(section.body().contains("dimension"));
            assertFalse(section.body().toLowerCase(Locale.ROOT).contains("vector["));
        }
    }

    @Test
    void rejectsNullInputs() {
        assertThrows(
                NullPointerException.class,
                () -> service.summarize(
                        null,
                        AffinityVector32.zeros(),
                        AffinityConfidence32.zeros(),
                        GetAffinitySummaryQuery.Language.en,
                        false));
    }

    private static String sectionBody(AffinitySummaryView view, String id) {
        return view.sections().stream()
                .filter(s -> id.equals(s.id()))
                .findFirst()
                .orElseThrow()
                .body();
    }

    private static AffinityVector32 vectorWith(Dim... dims) {
        List<BigDecimal> values = fill(BigDecimal.ZERO);
        for (Dim d : dims) {
            values.set(d.index(), d.value());
        }
        return AffinityVector32.of(values);
    }

    private static Dim dim(int dimensionId, String value) {
        return new Dim(dimensionId - 1, new BigDecimal(value));
    }

    private record Dim(int index, BigDecimal value) {}

    private static List<BigDecimal> fill(BigDecimal value) {
        List<BigDecimal> list = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            list.add(value);
        }
        return list;
    }
}
