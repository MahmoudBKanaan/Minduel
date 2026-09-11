package com.minduel.battle.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.domain.BattleState;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2075: emit representative {@code battle.transitions} events and assert the allowed label
 * set and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class BattleTransitionsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "participantId",
            "battleId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "latency_ms",
            "elapsed_ms");

    private SimpleMeterRegistry registry;
    private BattleTransitionsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new BattleTransitionsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("battle.transitions", BattleTransitionsMetrics.METRIC_NAME);
        assertEquals(Set.of("from", "to", "outcome", "latency"), BattleTransitionsMetrics.ALLOWED_LABELS);
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record(BattleState.RESERVED, BattleState.CONNECTING_CONTROL, true, 5);
        service.record(BattleState.CONNECTING_MEDIA, BattleState.NEGOTIATING_COMPETITION, true, 40);
        service.record(BattleState.PREPARING_ROUNDS, BattleState.ACTIVE, true, 80);
        service.record(BattleState.ACTIVE, BattleState.FINALISING, true, 120);
        service.record(BattleState.FINALISING, BattleState.COMPLETED, true, 15);
        service.record(BattleState.ACTIVE, BattleState.COMPLETED, false, 3);
        service.record(BattleState.COMPLETED, BattleState.ACTIVE, false, 2);

        service.record("token=abc", "alias=Shadow", "report_note=x", "42");
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000", "ACTIVE", "accepted", "lt_10ms");
        service.record("ACTIVE", "RECOVERING", "accepted", "50_100ms");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(BattleTransitionsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(BattleTransitionsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(BattleTransitionsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                if (BattleTransitionsMetrics.LABEL_LATENCY.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("lt_10ms|10_50ms|50_100ms|100_250ms|250_1000ms|ge_1000ms|unknown"),
                            tag.toString());
                }
                if (BattleTransitionsMetrics.LABEL_OUTCOME.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("accepted|rejected|unknown"), tag.toString());
                }
            }
        }
    }

    @Test
    void outcomeAndLatencyAreBounded() {
        assertEquals("accepted", BattleTransitionsMetrics.outcome(true));
        assertEquals("rejected", BattleTransitionsMetrics.outcome(false));
        assertEquals("accepted", BattleTransitionsMetrics.outcome("ACCEPTED"));
        assertEquals("rejected", BattleTransitionsMetrics.outcome("denied"));
        assertEquals("unknown", BattleTransitionsMetrics.outcome("token=x"));
        assertEquals("lt_10ms", BattleTransitionsMetrics.latencyBucket(2L));
        assertEquals("ge_1000ms", BattleTransitionsMetrics.latencyBucket(2000L));
        assertEquals("unknown", BattleTransitionsMetrics.latencyBucket(-1L));
        assertTrue(BattleTransitionsMetrics.isForbiddenLabelValue("1500"));
        assertFalse(BattleTransitionsMetrics.isForbiddenLabelValue("lt_10ms"));
        assertFalse(BattleTransitionsMetrics.isForbiddenLabelValue("ACTIVE"));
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
