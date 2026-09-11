package com.minduel.battle.observability;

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
 * Ticket 2065: emit representative {@code websocket.commands} events and assert the allowed label
 * set and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class WebsocketCommandsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "participantId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "battleId",
            "elapsed_ms",
            "latency_ms");

    private SimpleMeterRegistry registry;
    private WebsocketCommandsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new WebsocketCommandsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("websocket.commands", WebsocketCommandsMetrics.METRIC_NAME);
        assertEquals(Set.of("command_type", "outcome_code", "latency"), WebsocketCommandsMetrics.ALLOWED_LABELS);
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record("MATCH_ACCEPT", "APPLIED", 5);
        service.record("SUBMIT_PEER_SCORE", "ACCEPTED", 42);
        service.record("HEARTBEAT", "ACKNOWLEDGED", 1);
        service.record("LEAVE_BATTLE", "APPLIED", 120);
        service.record("SUBMIT_FAIRNESS_RESPONSE", "DUPLICATE", 80);
        service.record("NOT_A_REAL_COMMAND", "REJECTED_UNKNOWN_TYPE", 15);
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000", "token=abc", 2000);
        service.record("ANSWER_STARTED", "report_note=private", 60);
        service.record("ACK", "alias=ShadowKnight", 3);

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(WebsocketCommandsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(WebsocketCommandsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(WebsocketCommandsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                // latency must be a bucket, never a raw millisecond integer label
                if (WebsocketCommandsMetrics.LABEL_LATENCY.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("lt_10ms|10_50ms|50_100ms|100_250ms|250_1000ms|ge_1000ms|unknown"),
                            tag.toString());
                }
            }
        }
    }

    @Test
    void latencyIsBucketedNotRawMilliseconds() {
        assertEquals("lt_10ms", WebsocketCommandsMetrics.latencyBucket(0L));
        assertEquals("lt_10ms", WebsocketCommandsMetrics.latencyBucket(9L));
        assertEquals("10_50ms", WebsocketCommandsMetrics.latencyBucket(10L));
        assertEquals("50_100ms", WebsocketCommandsMetrics.latencyBucket(99L));
        assertEquals("100_250ms", WebsocketCommandsMetrics.latencyBucket(200L));
        assertEquals("250_1000ms", WebsocketCommandsMetrics.latencyBucket(500L));
        assertEquals("ge_1000ms", WebsocketCommandsMetrics.latencyBucket(1500L));
        assertEquals("unknown", WebsocketCommandsMetrics.latencyBucket(-1L));
        assertEquals("unknown", WebsocketCommandsMetrics.latencyBucket((Long) null));

        // Raw numbers are forbidden as label values
        assertTrue(WebsocketCommandsMetrics.isForbiddenLabelValue("42"));
        assertTrue(WebsocketCommandsMetrics.isForbiddenLabelValue("1500"));
        assertFalse(WebsocketCommandsMetrics.isForbiddenLabelValue("lt_10ms"));
    }

    @Test
    void commandAndOutcomeAreAllowListed() {
        assertEquals("SUBMIT_PEER_SCORE", WebsocketCommandsMetrics.commandType("submit_peer_score"));
        assertEquals("UNKNOWN", WebsocketCommandsMetrics.commandType("alias=x"));
        assertEquals("APPLIED", WebsocketCommandsMetrics.outcomeCode("applied"));
        assertEquals("unknown", WebsocketCommandsMetrics.outcomeCode("token=secret"));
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
