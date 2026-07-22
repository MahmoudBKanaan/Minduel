package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AffinitySummaryService;
import com.minduel.assessment.application.AffinitySummaryService.AffinitySummaryView;
import com.minduel.assessment.application.GetAffinitySummaryQuery;
import com.minduel.assessment.application.GetAffinitySummaryResult;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector32;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Safety wording for non-diagnostic affinity summaries (KB FR-008 / D-001 / D-005): no clinical, IQ,
 * protected-trait or certainty claims in owner-facing English or Arabic bands.
 */
final class AffinitySummarySafetyTest {
    private AffinitySummaryService service;

    /** Clinical / diagnostic / high-stakes language that must never appear in summary copy. */
    private static final List<String> CLINICAL_MARKERS = List.of(
            "diagnos",
            "disorder",
            "clinical",
            "psychiatr",
            "therap",
            "medication",
            "patholog",
            "symptom",
            "disease",
            "mental illness",
            "تشخيص",
            "اضطراب",
            "سريري");

    private static final List<String> IQ_MARKERS = List.of(
            "iq",
            "intelligence quotient",
            "iq test",
            "genius",
            "low intelligence",
            "high intelligence",
            "ذكاء",
            "معامل الذكاء");

    private static final List<String> PROTECTED_TRAIT_MARKERS = List.of(
            "race",
            "ethnicity",
            "ethnic",
            "religion",
            "religious",
            "disability",
            "sexual orientation",
            "gender identity",
            "national origin",
            "caste",
            "immigration status",
            "عرق",
            "دين",
            "إعاقة");

    private static final List<String> CERTAINTY_MARKERS = List.of(
            "always",
            "never wrong",
            "guaranteed",
            "certainly",
            "definitely you are",
            "proves that",
            "scientifically proven",
            "100% accurate",
            "you are diagnosed",
            "you suffer from",
            "دائمًا",
            "بالتأكيد");

    @BeforeEach
    void setUp() {
        service = new AffinitySummaryService();
    }

    @ParameterizedTest
    @EnumSource(GetAffinitySummaryQuery.Language.class)
    void summaryTextContainsNoClinicalIqProtectedOrCertaintyClaims(
            GetAffinitySummaryQuery.Language language) {
        for (AffinityVector32 vector : representativeVectors()) {
            AffinitySummaryView view = service.summarize(
                    UUID.randomUUID(),
                    vector,
                    AffinityConfidence32.ones(),
                    language,
                    true);
            String blob = concatenate(view);
            assertNoMarkers(blob, CLINICAL_MARKERS, "clinical");
            assertNoMarkers(blob, IQ_MARKERS, "iq");
            assertNoMarkers(blob, PROTECTED_TRAIT_MARKERS, "protected-trait");
            assertNoMarkers(blob, CERTAINTY_MARKERS, "certainty");
            assertFalse(AffinitySummaryService.containsProhibitedClinicalClaim(blob));
        }
    }

    @Test
    void englishAndArabicNoticesStateNonDiagnosticPurpose() {
        AffinitySummaryView en = service.summarize(
                UUID.randomUUID(),
                AffinityVector32.zeros(),
                AffinityConfidence32.ones(),
                GetAffinitySummaryQuery.Language.en,
                false);
        AffinitySummaryView ar = service.summarize(
                UUID.randomUUID(),
                AffinityVector32.zeros(),
                AffinityConfidence32.ones(),
                GetAffinitySummaryQuery.Language.ar,
                false);

        assertTrue(en.qualityNotice().toLowerCase(Locale.ROOT).contains("not a medical"));
        assertTrue(en.qualityNotice().toLowerCase(Locale.ROOT).contains("does not diagnose"));
        assertTrue(ar.qualityNotice().contains("ليس"));
        assertFalse(AffinitySummaryService.containsProhibitedClinicalClaim(en.qualityNotice()));
        assertFalse(AffinitySummaryService.containsProhibitedClinicalClaim(ar.qualityNotice()));
    }

    @Test
    void confidenceBandIsQualitativeNotACertaintyClaim() {
        AffinitySummaryView low = service.summarize(
                UUID.randomUUID(),
                AffinityVector32.zeros(),
                AffinityConfidence32.of(fill(new BigDecimal("0.10"))),
                GetAffinitySummaryQuery.Language.en,
                false);
        AffinitySummaryView high = service.summarize(
                UUID.randomUUID(),
                AffinityVector32.zeros(),
                AffinityConfidence32.ones(),
                GetAffinitySummaryQuery.Language.en,
                false);
        assertTrue(low.confidenceBand() == GetAffinitySummaryResult.ConfidenceBand.LOW
                || low.confidenceBand() == GetAffinitySummaryResult.ConfidenceBand.MEDIUM
                || low.confidenceBand() == GetAffinitySummaryResult.ConfidenceBand.HIGH);
        assertTrue(high.confidenceBand() == GetAffinitySummaryResult.ConfidenceBand.HIGH);
        // Band labels themselves are not absolute certainty claims in user-facing section bodies.
        for (var section : high.sections()) {
            assertFalse(section.body().toLowerCase(Locale.ROOT).contains("guaranteed"));
            assertFalse(section.body().toLowerCase(Locale.ROOT).contains("100%"));
        }
    }

    @Test
    void summaryDoesNotExposeRawScoresOrOpponentReferences() {
        List<BigDecimal> values = fill(BigDecimal.ZERO);
        values.set(0, new BigDecimal("0.876543"));
        AffinitySummaryView view = service.summarize(
                UUID.randomUUID(),
                AffinityVector32.of(values),
                AffinityConfidence32.ones(),
                GetAffinitySummaryQuery.Language.en,
                true);
        String blob = concatenate(view);
        assertFalse(blob.contains("0.876543"));
        assertFalse(blob.toLowerCase(Locale.ROOT).contains("opponent"));
        assertFalse(blob.toLowerCase(Locale.ROOT).contains("their vector"));
        assertFalse(blob.toLowerCase(Locale.ROOT).contains("dimension 1"));
    }

    @Test
    void prohibitedMarkerHelperDetectsClinicalAndIqLanguage() {
        assertTrue(AffinitySummaryService.containsProhibitedClinicalClaim("This is a diagnosis."));
        assertTrue(AffinitySummaryService.containsProhibitedClinicalClaim("personality disorder screen"));
        assertTrue(AffinitySummaryService.containsProhibitedClinicalClaim("iq test result"));
        assertFalse(AffinitySummaryService.containsProhibitedClinicalClaim(
                "You often prefer exploring unfamiliar ideas in conversation."));
    }

    private static void assertNoMarkers(String blob, List<String> markers, String family) {
        String lower = blob.toLowerCase(Locale.ROOT);
        for (String marker : markers) {
            assertFalse(
                    lower.contains(marker.toLowerCase(Locale.ROOT)),
                    () -> family + " marker present: " + marker + " in: " + blob);
        }
    }

    private static String concatenate(AffinitySummaryView view) {
        StringBuilder sb = new StringBuilder(view.qualityNotice()).append('\n');
        sb.append(view.confidenceBand().name()).append('\n');
        for (GetAffinitySummaryResult.SummarySection section : view.sections()) {
            sb.append(section.id())
                    .append(' ')
                    .append(section.title())
                    .append(' ')
                    .append(section.body())
                    .append('\n');
        }
        return sb.toString();
    }

    private static List<AffinityVector32> representativeVectors() {
        return Stream.of(
                        AffinityVector32.zeros(),
                        AffinityVector32.of(fill(BigDecimal.ONE)),
                        AffinityVector32.of(fill(BigDecimal.ONE.negate())),
                        AffinityVector32.of(fill(new BigDecimal("0.50"))),
                        AffinityVector32.of(fill(new BigDecimal("-0.50"))),
                        AffinityVector32.of(ramp()))
                .toList();
    }

    private static List<BigDecimal> fill(BigDecimal value) {
        List<BigDecimal> list = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            list.add(value);
        }
        return list;
    }

    private static List<BigDecimal> ramp() {
        List<BigDecimal> list = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            list.add(BigDecimal.valueOf((i / 31.0) * 2.0 - 1.0));
        }
        return list;
    }
}
