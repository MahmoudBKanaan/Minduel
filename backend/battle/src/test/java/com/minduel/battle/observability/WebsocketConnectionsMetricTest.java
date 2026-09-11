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
 * Ticket 2063: emit representative {@code websocket.connections} events and assert the allowed
 * label set and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class WebsocketConnectionsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "account_id",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "connectionId",
            "sessionId");

    private SimpleMeterRegistry registry;
    private WebsocketConnectionsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new WebsocketConnectionsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("websocket.connections", WebsocketConnectionsMetrics.METRIC_NAME);
        assertEquals(Set.of("state", "close_reason", "schema_version"), WebsocketConnectionsMetrics.ALLOWED_LABELS);
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record("open", "none", "v1");
        service.record("closed", "normal", "v1");
        service.record("upgrade_rejected", "auth_failed", "v1");
        service.record("closed", "protocol_violation", "1");
        service.record("closed", "backpressure", "unknown");

        // Attempt to smuggle sensitive material through sanitisation.
        service.record(
                "account_id=550e8400-e29b-41d4-a716-446655440000",
                "report_note=harassment details",
                "Bearer supersecrettokenvalue");
        service.record("open", "alias=ShadowKnight", "affinity_vector=[0.1,0.2]");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(WebsocketConnectionsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(WebsocketConnectionsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(WebsocketConnectionsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
            }
        }
    }

    @Test
    void policyRejectsForbiddenValuesAndMapsUnknowns() {
        assertEquals("open", WebsocketConnectionsMetrics.state("OPEN"));
        assertEquals("unknown", WebsocketConnectionsMetrics.state("token=abc"));
        assertEquals("normal", WebsocketConnectionsMetrics.closeReason("normal"));
        assertEquals("unknown", WebsocketConnectionsMetrics.closeReason("report_note=x"));
        assertEquals("v1", WebsocketConnectionsMetrics.schemaVersion("v1"));
        assertEquals("unknown", WebsocketConnectionsMetrics.schemaVersion("550e8400-e29b-41d4-a716-446655440000"));
        assertTrue(WebsocketConnectionsMetrics.isForbiddenLabelValue("alias=Cool"));
        assertTrue(WebsocketConnectionsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(WebsocketConnectionsMetrics.isForbiddenLabelValue("open"));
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
