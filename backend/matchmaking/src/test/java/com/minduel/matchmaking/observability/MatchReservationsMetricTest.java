package com.minduel.matchmaking.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.observability.MatchReservationsMetrics.Outcome;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tickets 2070–2071: emit representative {@code match.reservations} events and assert the allowed
 * label set ({@code created}, {@code accepted}, {@code declined}, {@code expired}, {@code conflict})
 * and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class MatchReservationsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "matchId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "reason",
            "partition");

    private SimpleMeterRegistry registry;
    private MatchReservationsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new MatchReservationsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("match.reservations", MatchReservationsMetrics.METRIC_NAME);
        assertEquals(
                Set.of("created", "accepted", "declined", "expired", "conflict"),
                MatchReservationsMetrics.ALLOWED_LABELS);
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.recordCreated();
        service.recordAccepted();
        service.recordDeclined();
        service.recordExpired();
        service.recordConflict();
        service.record("RESERVATION_EXISTS");
        service.record("token=secret");
        service.record("alias=ShadowKnight");
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000");
        service.record("report_note=private narrative");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(MatchReservationsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(MatchReservationsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            int trueCount = 0;
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(MatchReservationsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertTrue(
                        MatchReservationsMetrics.TRUE.equals(tag.getValue())
                                || MatchReservationsMetrics.FALSE.equals(tag.getValue()),
                        "flag must be true/false: " + tag);
                if (MatchReservationsMetrics.TRUE.equals(tag.getValue())) {
                    trueCount++;
                }
                assertFalse(containsUuid(tag.getValue()), tag.toString());
            }
            assertEquals(1, trueCount, "exactly one outcome flag must be true");
        }
    }

    @Test
    void outcomeTagsAreOneHot() {
        Map<String, String> created = MatchReservationsMetrics.outcomeTags(Outcome.CREATED);
        assertEquals("true", created.get("created"));
        assertEquals("false", created.get("accepted"));
        assertEquals("false", created.get("declined"));
        assertEquals("false", created.get("expired"));
        assertEquals("false", created.get("conflict"));

        Map<String, String> accepted = MatchReservationsMetrics.outcomeTags(Outcome.ACCEPTED);
        assertEquals("true", accepted.get("accepted"));
        assertEquals("false", accepted.get("created"));

        assertEquals(Outcome.CREATED, MatchReservationsMetrics.outcome("OK"));
        assertEquals(Outcome.ACCEPTED, MatchReservationsMetrics.outcome("accept"));
        assertEquals(Outcome.DECLINED, MatchReservationsMetrics.outcome("declined"));
        assertEquals(Outcome.EXPIRED, MatchReservationsMetrics.outcome("timeout"));
        assertEquals(Outcome.CONFLICT, MatchReservationsMetrics.outcome("RESERVATION_EXISTS"));
        assertEquals(Outcome.CONFLICT, MatchReservationsMetrics.outcome("token=x"));
        assertEquals(Outcome.CONFLICT, MatchReservationsMetrics.outcome("alias=y"));
    }

    @Test
    void forbiddenSensitiveValuesAreRejected() {
        assertTrue(MatchReservationsMetrics.isForbiddenLabelValue(null));
        assertTrue(MatchReservationsMetrics.isForbiddenLabelValue(""));
        assertTrue(MatchReservationsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertTrue(MatchReservationsMetrics.isForbiddenLabelValue("token=abc"));
        assertTrue(MatchReservationsMetrics.isForbiddenLabelValue("affinity_vector=[0.1]"));
        assertTrue(MatchReservationsMetrics.isForbiddenLabelValue("report_note=x"));
        assertTrue(MatchReservationsMetrics.isForbiddenLabelValue("alias=Cool"));
        assertFalse(MatchReservationsMetrics.isForbiddenLabelValue("true"));
        assertFalse(MatchReservationsMetrics.isForbiddenLabelValue("false"));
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
