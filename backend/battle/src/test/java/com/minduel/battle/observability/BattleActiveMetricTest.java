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
 * Ticket 2073: emit representative {@code battle.active} events and assert the allowed label set and
 * absence of prohibited values (KB NFR-016 / NFR-037).
 */
class BattleActiveMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "participantId",
            "battleId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "sessionId");

    private SimpleMeterRegistry registry;
    private BattleActiveMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new BattleActiveMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("battle.active", BattleActiveMetrics.METRIC_NAME);
        assertEquals(Set.of("state", "round"), BattleActiveMetrics.ALLOWED_LABELS);
        assertTrue(BattleActiveMetrics.isAllowedLabel("state"));
        assertFalse(BattleActiveMetrics.isAllowedLabel("participantId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record(BattleState.RESERVED, null);
        service.record(BattleState.CONNECTING_CONTROL, null);
        service.record(BattleState.ACTIVE, 1);
        service.record(BattleState.ACTIVE, 5);
        service.record(BattleState.ACTIVE, 10);
        service.record(BattleState.RECOVERING, 3);
        service.record(BattleState.FINALISING, 10);
        service.record(BattleState.COMPLETED, 10);
        service.record(BattleState.TERMINATED, 2);

        service.record("token=abc", "alias=Shadow");
        service.record(
                "account_id=550e8400-e29b-41d4-a716-446655440000",
                "participant_id=550e8400-e29b-41d4-a716-446655440001");
        service.record("ACTIVE", "report_note=private");
        service.record("ACTIVE", "7");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(BattleActiveMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(BattleActiveMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(BattleActiveMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("participant"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
            }
        }
    }

    @Test
    void stateAndRoundAreLowCardinality() {
        assertEquals("ACTIVE", BattleActiveMetrics.state(BattleState.ACTIVE));
        assertEquals("unknown", BattleActiveMetrics.state("token=x"));
        assertEquals("none", BattleActiveMetrics.round((Integer) null));
        assertEquals("1", BattleActiveMetrics.round(1));
        assertEquals("10", BattleActiveMetrics.round(10));
        assertEquals("unknown", BattleActiveMetrics.round(0));
        assertEquals("unknown", BattleActiveMetrics.round(11));
        assertTrue(BattleActiveMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(BattleActiveMetrics.isForbiddenLabelValue("ACTIVE"));
        assertFalse(BattleActiveMetrics.isForbiddenLabelValue("5"));
        assertFalse(BattleActiveMetrics.isForbiddenLabelValue("none"));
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
