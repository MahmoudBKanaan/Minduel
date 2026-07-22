package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ItemWeight;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class AssessmentQualityServiceTest {
    private final AssessmentQualityService service = new AssessmentQualityService();

    @Test
    void calculatesAnsweredRatioConsistencyCoverageAndFlags() {
        UUID versionId = UUID.randomUUID();
        UUID progressId = UUID.randomUUID();
        List<AssessmentItem> items = new ArrayList<>();
        List<AssessmentResponse> responses = new ArrayList<>();
        Map<UUID, List<ItemWeight>> weights = new HashMap<>();
        Instant now = Instant.parse("2026-07-25T16:00:00Z");

        for (int i = 1; i <= 100; i++) {
            AssessmentItem item = item(versionId, i, false);
            items.add(item);
            List<ItemWeight> w = new ArrayList<>();
            for (short d = 1; d <= 32; d++) {
                w.add(new ItemWeight(item.id(), d, BigDecimal.valueOf(0.1)));
            }
            weights.put(item.id(), w);
            responses.add(AssessmentResponse.capture(
                    UUID.randomUUID(),
                    progressId,
                    item.id(),
                    AssessmentResponse.ANSWER_POSITIVE,
                    UUID.randomUUID(),
                    now));
        }

        // SAME pair with opposite answers → contradiction.
        UUID a = items.get(0).id();
        UUID b = items.get(1).id();
        responses.set(
                1,
                AssessmentResponse.capture(
                        responses.get(1).id(),
                        progressId,
                        b,
                        AssessmentResponse.ANSWER_NEGATIVE,
                        responses.get(1).clientCommandId(),
                        now));
        List<ConsistencyPair> pairs = List.of(new ConsistencyPair(
                UUID.randomUUID(), versionId, a, b, "SAME", BigDecimal.ONE));

        AssessmentQualityService.QualityReport report = service.evaluate(items, responses, pairs, weights);
        assertEquals(1.0, report.answeredRatio(), 0.0001);
        assertTrue(report.weightedContradictionRate() > 0);
        assertTrue(report.consistency() < 1.0);
        assertEquals(32, report.coverageByDimension().size());
        assertTrue(report.coverageByDimension().get(1) > 0);
        assertTrue(report.qualityFlags().containsKey("answeredRatio"));
        assertTrue(report.matchingEligible() || report.qualityState() != null);
    }

    @Test
    void incompleteAnswersRequireRetake() {
        UUID versionId = UUID.randomUUID();
        List<AssessmentItem> items = List.of(item(versionId, 1, false));
        AssessmentQualityService.QualityReport report =
                service.evaluate(items, List.of(), List.of(), Map.of());
        assertEquals(CompleteAssessmentResult.QualityState.RETAKE_REQUIRED, report.qualityState());
        assertEquals(0.0, report.answeredRatio(), 0.0001);
    }

    @Test
    void calculatesBoundedVectorValues() {
        UUID versionId = UUID.randomUUID();
        UUID progressId = UUID.randomUUID();
        AssessmentItem item = item(versionId, 1, false);
        List<ItemWeight> w = List.of(new ItemWeight(item.id(), (short) 1, BigDecimal.ONE));
        List<AssessmentResponse> responses = List.of(AssessmentResponse.capture(
                UUID.randomUUID(),
                progressId,
                item.id(),
                AssessmentResponse.ANSWER_POSITIVE,
                UUID.randomUUID(),
                Instant.parse("2026-07-25T16:00:00Z")));
        float[] values = service.calculateVectorValues(List.of(item), responses, Map.of(item.id(), w));
        assertEquals(32, values.length);
        assertEquals(1.0f, values[0], 0.0001f);
    }

    private static AssessmentItem item(UUID versionId, int ordinal, boolean reverse) {
        List<BigDecimal> weights = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            weights.add(BigDecimal.ZERO);
        }
        UUID id = UUID.randomUUID();
        return AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        id, versionId, "k" + ordinal, ordinal, reverse, BigDecimal.ONE, "DRAFT"),
                weights);
    }
}
