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
 * Tickets 2076–2077: emit representative {@code peer_score.submissions} events and assert the
 * allowed label set and absence of prohibited values (KB NFR-016 / NFR-037 / BR-018).
 */
class PeerScoreSubmissionsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "participantId",
            "scorerId",
            "battleId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "score",
            "latency_ms");

    private SimpleMeterRegistry registry;
    private PeerScoreSubmissionsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new PeerScoreSubmissionsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("peer_score.submissions", PeerScoreSubmissionsMetrics.METRIC_NAME);
        assertEquals(Set.of("score_bucket", "ack_latency"), PeerScoreSubmissionsMetrics.ALLOWED_LABELS);
        assertFalse(PeerScoreSubmissionsMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        for (int score = 0; score <= 10; score++) {
            service.record(score, 5L + score);
        }
        service.record(7, 120);
        service.record(10, 1500);
        service.record(-1, 20);
        service.record(11, 20);

        service.record("token=abc", "alias=Shadow");
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000", "report_note=private");
        service.record("8", "lt_10ms");
        service.record("affinity_vector=[0.1]", "42");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(PeerScoreSubmissionsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(PeerScoreSubmissionsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(PeerScoreSubmissionsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("account"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                if (PeerScoreSubmissionsMetrics.LABEL_ACK_LATENCY.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("lt_10ms|10_50ms|50_100ms|100_250ms|250_1000ms|ge_1000ms|unknown"),
                            tag.toString());
                }
                if (PeerScoreSubmissionsMetrics.LABEL_SCORE_BUCKET.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("^(10|[0-9])$|unknown"), tag.toString());
                }
            }
        }
    }

    @Test
    void scoreAndAckLatencyAreBucketed() {
        assertEquals("0", PeerScoreSubmissionsMetrics.scoreBucket(0));
        assertEquals("10", PeerScoreSubmissionsMetrics.scoreBucket(10));
        assertEquals("unknown", PeerScoreSubmissionsMetrics.scoreBucket(-1));
        assertEquals("unknown", PeerScoreSubmissionsMetrics.scoreBucket(11));
        assertEquals("lt_10ms", PeerScoreSubmissionsMetrics.ackLatencyBucket(3L));
        assertEquals("10_50ms", PeerScoreSubmissionsMetrics.ackLatencyBucket(25L));
        assertEquals("ge_1000ms", PeerScoreSubmissionsMetrics.ackLatencyBucket(2000L));
        assertTrue(PeerScoreSubmissionsMetrics.isForbiddenLabelValue("1500"));
        assertTrue(PeerScoreSubmissionsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(PeerScoreSubmissionsMetrics.isForbiddenLabelValue("7"));
        assertFalse(PeerScoreSubmissionsMetrics.isForbiddenLabelValue("lt_10ms"));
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
