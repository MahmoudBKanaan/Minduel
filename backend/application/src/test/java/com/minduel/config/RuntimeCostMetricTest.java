package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tickets 2096–2097: emit representative {@code runtime.cost} events and assert the allowed label
 * set (service/category and cost bucket) and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class RuntimeCostMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId", "alias", "vector", "affinity_vector", "report_note", "token", "amount", "currency", "invoice");

    private SimpleMeterRegistry registry;
    private RuntimeCostMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new RuntimeCostMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("runtime.cost", RuntimeCostMetrics.METRIC_NAME);
        assertEquals(Set.of("service_category", "cost_bucket"), RuntimeCostMetrics.ALLOWED_LABELS);
        assertFalse(RuntimeCostMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record("API", 0);
        service.record("DATABASE", 50);
        service.record("REDIS", 200);
        service.record("MEDIA", 2_000);
        service.record("TURN", 15_000);
        service.record("NOTIFICATION", 10);
        service.record("OBSERVABILITY", 80);
        service.record("MODERATION", 500);
        service.record("LIVEKIT", "high");
        service.record("POSTGRES", "medium");

        service.record("token=secret", "alias=Shadow");
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000", "report_note=private");
        service.record("API", "12.34");
        service.record("COMPUTE", "low");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(RuntimeCostMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(RuntimeCostMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(RuntimeCostMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                if (RuntimeCostMetrics.LABEL_COST_BUCKET.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("free|low|medium|high|very_high|unknown"), tag.toString());
                }
            }
        }
    }

    @Test
    void serviceCategoryAndCostBucketsAreBounded() {
        assertEquals("API", RuntimeCostMetrics.serviceCategory("http"));
        assertEquals("DATABASE", RuntimeCostMetrics.serviceCategory("postgres"));
        assertEquals("MEDIA", RuntimeCostMetrics.serviceCategory("livekit"));
        assertEquals("TURN", RuntimeCostMetrics.serviceCategory("relay"));
        assertEquals("unknown", RuntimeCostMetrics.serviceCategory("token=x"));
        assertEquals("free", RuntimeCostMetrics.costBucketFromUnits(0L));
        assertEquals("low", RuntimeCostMetrics.costBucketFromUnits(50L));
        assertEquals("medium", RuntimeCostMetrics.costBucketFromUnits(200L));
        assertEquals("high", RuntimeCostMetrics.costBucketFromUnits(2_000L));
        assertEquals("very_high", RuntimeCostMetrics.costBucketFromUnits(50_000L));
        assertEquals("high", RuntimeCostMetrics.costBucket("HIGH"));
        assertTrue(RuntimeCostMetrics.isForbiddenLabelValue("12.34"));
        assertTrue(RuntimeCostMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(RuntimeCostMetrics.isForbiddenLabelValue("MEDIA"));
        assertFalse(RuntimeCostMetrics.isForbiddenLabelValue("low"));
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
