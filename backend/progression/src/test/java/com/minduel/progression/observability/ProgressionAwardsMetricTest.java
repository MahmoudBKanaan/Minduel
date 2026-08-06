package com.minduel.progression.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.observability.ProgressionAwardsMetrics.Status;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2081: emit representative {@code progression.awards} events and assert the allowed label
 * set and absence of prohibited values (KB NFR-016 / NFR-037 / D-015).
 */
class ProgressionAwardsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "battleId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "amount",
            "newTotal",
            "previousTotal");

    private SimpleMeterRegistry registry;
    private ProgressionAwardsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new ProgressionAwardsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("progression.awards", ProgressionAwardsMetrics.METRIC_NAME);
        assertEquals(Set.of("applied", "held", "pending", "amount_bucket"), ProgressionAwardsMetrics.ALLOWED_LABELS);
        assertFalse(ProgressionAwardsMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record(Status.APPLIED, new BigDecimal("0.00"));
        service.record(Status.APPLIED, new BigDecimal("0.15"));
        service.record(Status.APPLIED, new BigDecimal("0.40"));
        service.record(Status.HELD, new BigDecimal("0.60"));
        service.record(Status.PENDING, new BigDecimal("0.90"));
        service.record(Status.PENDING, new BigDecimal("1.00"));
        service.record("APPLIED", new BigDecimal("0.25"));
        service.record("REVERSED", new BigDecimal("0.10"));

        service.record("token=secret", new BigDecimal("0.20"));
        service.record("alias=Shadow", new BigDecimal("0.20"));
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000", new BigDecimal("0.20"));
        service.record(Status.APPLIED, "0.123456"); // raw amount as bucket must be rejected
        service.record(Status.APPLIED, "0_0.25");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(ProgressionAwardsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(ProgressionAwardsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            int statusTrue = 0;
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(ProgressionAwardsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                if (Set.of("applied", "held", "pending").contains(tag.getKey())) {
                    assertTrue(
                            ProgressionAwardsMetrics.TRUE.equals(tag.getValue())
                                    || ProgressionAwardsMetrics.FALSE.equals(tag.getValue()),
                            tag.toString());
                    if (ProgressionAwardsMetrics.TRUE.equals(tag.getValue())) {
                        statusTrue++;
                    }
                }
                if (ProgressionAwardsMetrics.LABEL_AMOUNT_BUCKET.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("0|0_0\\.25|0\\.25_0\\.50|0\\.50_0\\.75|0\\.75_1\\.00|unknown"),
                            tag.toString());
                }
            }
            assertEquals(1, statusTrue, "exactly one status flag must be true");
        }
    }

    @Test
    void statusAndAmountBucketsAreBounded() {
        Map<String, String> applied = ProgressionAwardsMetrics.statusTags(Status.APPLIED);
        assertEquals("true", applied.get("applied"));
        assertEquals("false", applied.get("held"));
        assertEquals("false", applied.get("pending"));

        assertEquals(Status.APPLIED, ProgressionAwardsMetrics.status("applied"));
        assertEquals(Status.HELD, ProgressionAwardsMetrics.status("HELD"));
        assertEquals(Status.PENDING, ProgressionAwardsMetrics.status("token=x"));

        assertEquals("0", ProgressionAwardsMetrics.amountBucket(BigDecimal.ZERO));
        assertEquals("0_0.25", ProgressionAwardsMetrics.amountBucket(new BigDecimal("0.25")));
        assertEquals("0.25_0.50", ProgressionAwardsMetrics.amountBucket(new BigDecimal("0.50")));
        assertEquals("0.50_0.75", ProgressionAwardsMetrics.amountBucket(new BigDecimal("0.75")));
        assertEquals("0.75_1.00", ProgressionAwardsMetrics.amountBucket(new BigDecimal("1.00")));
        assertEquals("unknown", ProgressionAwardsMetrics.amountBucket(new BigDecimal("1.01")));
        assertEquals("unknown", ProgressionAwardsMetrics.amountBucket(new BigDecimal("-0.1")));

        assertTrue(ProgressionAwardsMetrics.isForbiddenLabelValue("0.42"));
        assertTrue(ProgressionAwardsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(ProgressionAwardsMetrics.isForbiddenLabelValue("0_0.25"));
        assertFalse(ProgressionAwardsMetrics.isForbiddenLabelValue("true"));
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
