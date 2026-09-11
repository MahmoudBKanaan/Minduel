package com.minduel.common.observability;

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
 * Ticket 2095: emit representative {@code redis.operations} events and assert the allowed label set
 * and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class RedisOperationsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "key",
            "redis_key",
            "latency_ms",
            "command");

    private SimpleMeterRegistry registry;
    private RedisOperationsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new RedisOperationsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("redis.operations", RedisOperationsMetrics.METRIC_NAME);
        assertEquals(Set.of("command_family", "result", "latency"), RedisOperationsMetrics.ALLOWED_LABELS);
        assertFalse(RedisOperationsMetrics.isAllowedLabel("accountId"));
        assertFalse(RedisOperationsMetrics.isAllowedLabel("key"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record("GET", true, 0);
        service.record("HGET", true, 3);
        service.record("EVAL", true, 15);
        service.record("ZADD", true, 40);
        service.record("DEL", false, 80);
        service.record("SCRIPT", true, 150);
        service.record("PING", true, 1);

        service.record("token=secret", "alias=Shadow", "report_note=x");
        service.record("minduel:queue:en:550e8400-e29b-41d4-a716-446655440000", "account_id=abc", "42");
        service.record("HASH", "SUCCESS", "1_5ms");
        service.record("KEY", "TIMEOUT", "ge_100ms");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(RedisOperationsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(RedisOperationsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(RedisOperationsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("minduel:"), tag.toString());
                if (RedisOperationsMetrics.LABEL_LATENCY.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("lt_1ms|1_5ms|5_20ms|20_50ms|50_100ms|ge_100ms|unknown"),
                            tag.toString());
                }
                if (RedisOperationsMetrics.LABEL_RESULT.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("SUCCESS|ERROR|TIMEOUT|NIL|BUSY|UNKNOWN|unknown"), tag.toString());
                }
            }
        }
    }

    @Test
    void commandFamilyResultAndLatencyAreBounded() {
        assertEquals("STRING", RedisOperationsMetrics.commandFamily("GET"));
        assertEquals("HASH", RedisOperationsMetrics.commandFamily("hset"));
        assertEquals("SCRIPT", RedisOperationsMetrics.commandFamily("EVALSHA"));
        assertEquals("unknown", RedisOperationsMetrics.commandFamily("token=x"));
        assertEquals("unknown", RedisOperationsMetrics.commandFamily("minduel:queue:en:abc"));
        assertEquals("SUCCESS", RedisOperationsMetrics.result(true));
        assertEquals("ERROR", RedisOperationsMetrics.result(false));
        assertEquals("TIMEOUT", RedisOperationsMetrics.result("timed_out"));
        assertEquals("lt_1ms", RedisOperationsMetrics.latencyBucket(0L));
        assertEquals("1_5ms", RedisOperationsMetrics.latencyBucket(3L));
        assertEquals("ge_100ms", RedisOperationsMetrics.latencyBucket(200L));
        assertTrue(RedisOperationsMetrics.isForbiddenLabelValue("42"));
        assertTrue(RedisOperationsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(RedisOperationsMetrics.isForbiddenLabelValue("HASH"));
        assertFalse(RedisOperationsMetrics.isForbiddenLabelValue("1_5ms"));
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
