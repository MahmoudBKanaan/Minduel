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
 * Tickets 2092–2093: emit representative {@code database.pool} events and assert the allowed label
 * set (active, idle, pending, timeout) and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class DatabasePoolMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "jdbcUrl",
            "password",
            "hostname",
            "poolName");

    private SimpleMeterRegistry registry;
    private DatabasePoolMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new DatabasePoolMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("database.pool", DatabasePoolMetrics.METRIC_NAME);
        assertEquals(Set.of("active", "idle", "pending", "timeout"), DatabasePoolMetrics.ALLOWED_LABELS);
        assertFalse(DatabasePoolMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record(0, 5, 0, false);
        service.record(3, 10, 1, false);
        service.record(15, 5, 8, true);
        service.record(40, 2, 12, false);
        service.record(60, 0, 25, true);

        service.record("token=abc", "alias=Shadow", "report_note=x", "jdbc:postgresql://secret");
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000", "42", "99", "password=secret");
        service.record("1_5", "6_20", "0", "no");
        service.record("21_50", "1_5", "1_5", "yes");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(DatabasePoolMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(DatabasePoolMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(DatabasePoolMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("jdbc"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("password"), tag.toString());
                if (DatabasePoolMetrics.LABEL_TIMEOUT.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("yes|no|unknown"), tag.toString());
                } else {
                    assertTrue(tag.getValue().matches("0|1_5|6_20|21_50|50_plus|unknown"), tag.toString());
                }
            }
        }
    }

    @Test
    void countBucketsAndTimeoutAreBounded() {
        assertEquals("0", DatabasePoolMetrics.countBucket(0));
        assertEquals("1_5", DatabasePoolMetrics.countBucket(3));
        assertEquals("6_20", DatabasePoolMetrics.countBucket(12));
        assertEquals("21_50", DatabasePoolMetrics.countBucket(40));
        assertEquals("50_plus", DatabasePoolMetrics.countBucket(80));
        assertEquals("unknown", DatabasePoolMetrics.countBucket(-1));
        assertEquals("yes", DatabasePoolMetrics.timeout(true));
        assertEquals("no", DatabasePoolMetrics.timeout(false));
        assertEquals("unknown", DatabasePoolMetrics.timeout("token=x"));
        assertTrue(DatabasePoolMetrics.isForbiddenLabelValue("42"));
        assertTrue(DatabasePoolMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(DatabasePoolMetrics.isForbiddenLabelValue("1_5"));
        assertFalse(DatabasePoolMetrics.isForbiddenLabelValue("yes"));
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
