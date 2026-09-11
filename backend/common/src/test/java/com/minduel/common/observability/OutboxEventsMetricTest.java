package com.minduel.common.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2091: emit representative {@code outbox.events} events and assert the allowed label set and
 * absence of prohibited values (KB NFR-016 / NFR-037).
 */
class OutboxEventsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "aggregateId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "payload",
            "email",
            "retry");

    private SimpleMeterRegistry registry;
    private OutboxEventsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new OutboxEventsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("outbox.events", OutboxEventsMetrics.METRIC_NAME);
        assertEquals(Set.of("type", "pending_age", "retry_count"), OutboxEventsMetrics.ALLOWED_LABELS);
        assertFalse(OutboxEventsMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record("MATCH_FOUND", Duration.ofMillis(200), 0);
        service.record("MATCH_RELEASED", Duration.ofSeconds(5), 1);
        service.record("BATTLE_RESULT_READY", Duration.ofSeconds(30), 2);
        service.record("EXPERIENCE_UPDATED", Duration.ofMinutes(2), 4);
        service.record("PRIVACY_EXPORT_READY", Duration.ofMinutes(10), 8);
        service.record("SAFETY_REPORT_CREATED", Duration.ofMinutes(20), 10);
        service.record("SOME_CUSTOM_EVENT", Duration.ofSeconds(1), 0);

        service.record("token=secret", "alias=Shadow", "report_note=x");
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000", "1500", "42");
        service.record("MATCH_FOUND", "1_10s", "0");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(OutboxEventsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(OutboxEventsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(OutboxEventsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("payload"), tag.toString());
                if (OutboxEventsMetrics.LABEL_PENDING_AGE.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("0_1s|1_10s|10_60s|1_5m|5_15m|15m_plus|unknown"), tag.toString());
                }
                if (OutboxEventsMetrics.LABEL_RETRY_COUNT.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("0|1|2_3|4_7|8_plus|unknown"), tag.toString());
                }
            }
        }
    }

    @Test
    void typeAgeAndRetryAreBucketed() {
        assertEquals("MATCH_FOUND", OutboxEventsMetrics.type("MATCH_FOUND"));
        assertEquals("BATTLE_RESULT", OutboxEventsMetrics.type("BATTLE_RESULT_READY"));
        assertEquals("GENERIC", OutboxEventsMetrics.type("CUSTOM_WIRE_EVENT"));
        assertEquals("unknown", OutboxEventsMetrics.type("token=x"));
        assertEquals("0_1s", OutboxEventsMetrics.pendingAgeBucket(Duration.ofMillis(100)));
        assertEquals("15m_plus", OutboxEventsMetrics.pendingAgeBucket(Duration.ofMinutes(20)));
        assertEquals("0", OutboxEventsMetrics.retryCountBucket(0));
        assertEquals("1", OutboxEventsMetrics.retryCountBucket(1));
        assertEquals("2_3", OutboxEventsMetrics.retryCountBucket(3));
        assertEquals("8_plus", OutboxEventsMetrics.retryCountBucket(12));
        assertTrue(OutboxEventsMetrics.isForbiddenLabelValue("42"));
        assertTrue(OutboxEventsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(OutboxEventsMetrics.isForbiddenLabelValue("MATCH_FOUND"));
        assertFalse(OutboxEventsMetrics.isForbiddenLabelValue("1_10s"));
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
