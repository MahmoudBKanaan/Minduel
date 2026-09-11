package com.minduel.battle.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.observability.FairnessResponsesMetrics.Aggregate;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2079: emit representative {@code fairness.responses} events and assert the allowed label
 * set (FAIR / UNFAIR / NO_RESPONSE aggregate only) and absence of prohibited values (KB NFR-016 /
 * NFR-037).
 */
class FairnessResponsesMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "participantId",
            "scorerId",
            "battleId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "strike",
            "round");

    private SimpleMeterRegistry registry;
    private FairnessResponsesMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new FairnessResponsesMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("fairness.responses", FairnessResponsesMetrics.METRIC_NAME);
        assertEquals(Set.of("FAIR", "UNFAIR", "NO_RESPONSE"), FairnessResponsesMetrics.ALLOWED_LABELS);
        assertTrue(FairnessResponsesMetrics.isAllowedLabel("FAIR"));
        assertFalse(FairnessResponsesMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.recordFair();
        service.recordUnfair();
        service.recordNoResponse();
        service.record(FairnessResponse.Verdict.FAIR);
        service.record(FairnessResponse.Verdict.UNFAIR);
        service.record(FairnessResponse.Verdict.NO_RESPONSE);
        service.record("TIMEOUT");

        service.record("token=secret");
        service.record("alias=ShadowKnight");
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000");
        service.record("report_note=private narrative");
        service.record("affinity_vector=[0.1,0.2]");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(FairnessResponsesMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(FairnessResponsesMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            int trueCount = 0;
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(FairnessResponsesMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertTrue(
                        FairnessResponsesMetrics.TRUE.equals(tag.getValue())
                                || FairnessResponsesMetrics.FALSE.equals(tag.getValue()),
                        "flag must be true/false: " + tag);
                if (FairnessResponsesMetrics.TRUE.equals(tag.getValue())) {
                    trueCount++;
                }
                assertFalse(containsUuid(tag.getValue()), tag.toString());
            }
            assertEquals(1, trueCount, "exactly one aggregate flag must be true");
        }
    }

    @Test
    void aggregateTagsAreOneHot() {
        Map<String, String> fair = FairnessResponsesMetrics.aggregateTags(Aggregate.FAIR);
        assertEquals("true", fair.get("FAIR"));
        assertEquals("false", fair.get("UNFAIR"));
        assertEquals("false", fair.get("NO_RESPONSE"));

        Map<String, String> unfair = FairnessResponsesMetrics.aggregateTags(Aggregate.UNFAIR);
        assertEquals("true", unfair.get("UNFAIR"));

        Map<String, String> none = FairnessResponsesMetrics.aggregateTags(Aggregate.NO_RESPONSE);
        assertEquals("true", none.get("NO_RESPONSE"));

        assertEquals(Aggregate.FAIR, FairnessResponsesMetrics.aggregate("fair"));
        assertEquals(Aggregate.UNFAIR, FairnessResponsesMetrics.aggregate("UNFAIR"));
        assertEquals(Aggregate.NO_RESPONSE, FairnessResponsesMetrics.aggregate("timeout"));
        assertEquals(Aggregate.NO_RESPONSE, FairnessResponsesMetrics.aggregate("token=x"));
        assertEquals(Aggregate.FAIR, FairnessResponsesMetrics.aggregate(FairnessResponse.Verdict.FAIR));
    }

    @Test
    void forbiddenSensitiveValuesAreRejected() {
        assertTrue(FairnessResponsesMetrics.isForbiddenLabelValue(null));
        assertTrue(FairnessResponsesMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertTrue(FairnessResponsesMetrics.isForbiddenLabelValue("token=abc"));
        assertTrue(FairnessResponsesMetrics.isForbiddenLabelValue("report_note=x"));
        assertTrue(FairnessResponsesMetrics.isForbiddenLabelValue("alias=Cool"));
        assertTrue(FairnessResponsesMetrics.isForbiddenLabelValue("affinity_vector=[0.1]"));
        assertFalse(FairnessResponsesMetrics.isForbiddenLabelValue("true"));
        assertFalse(FairnessResponsesMetrics.isForbiddenLabelValue("false"));
    }

    private static Set<String> tagKeys(Meter.Id id) {
        Set<String> keys = new HashSet<>();
        id.getTags().forEach(t -> keys.add(t.getKey()));
        return keys;
    }

    private static boolean containsUuid(String value) {
        return value != null
                && value.matches("(?s).*[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}.*");
    }
}
