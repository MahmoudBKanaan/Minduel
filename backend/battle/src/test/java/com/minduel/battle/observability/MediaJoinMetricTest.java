package com.minduel.battle.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.MediaQualityEventService.IceCandidateType;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tickets 2082–2083: emit representative {@code media.join} events and assert the allowed label set
 * (success/failure, duration bucket, candidate type) and absence of prohibited values (KB NFR-016 /
 * NFR-037).
 */
class MediaJoinMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "battleId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "roomKey",
            "duration_ms",
            "elapsed_ms");

    private SimpleMeterRegistry registry;
    private MediaJoinMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new MediaJoinMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("media.join", MediaJoinMetrics.METRIC_NAME);
        assertEquals(Set.of("outcome", "duration", "candidate_type"), MediaJoinMetrics.ALLOWED_LABELS);
        assertFalse(MediaJoinMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record(true, 50, IceCandidateType.HOST);
        service.record(true, 300, IceCandidateType.SRFLX);
        service.record(true, 800, IceCandidateType.PRFLX);
        service.record(true, 2000, IceCandidateType.RELAY);
        service.record(false, 12_000, IceCandidateType.UNKNOWN);
        service.record(false, 1500, IceCandidateType.RELAY);

        service.record("token=abc", "alias=Shadow", "report_note=x");
        service.record("account_id=550e8400-e29b-41d4-a716-446655440000", "1500", "HOST");
        service.record("success", "1_3s", "HOST");
        service.record("failure", "ge_10s", "RELAY");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(MediaJoinMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(MediaJoinMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(MediaJoinMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                if (MediaJoinMetrics.LABEL_OUTCOME.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("success|failure|unknown"), tag.toString());
                }
                if (MediaJoinMetrics.LABEL_DURATION.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("lt_100ms|100_500ms|500_1000ms|1_3s|3_10s|ge_10s|unknown"),
                            tag.toString());
                }
                if (MediaJoinMetrics.LABEL_CANDIDATE_TYPE.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("HOST|SRFLX|PRFLX|RELAY|UNKNOWN|unknown"), tag.toString());
                }
            }
        }
    }

    @Test
    void durationAndCandidateAreBucketedAllowListed() {
        assertEquals("success", MediaJoinMetrics.outcome(true));
        assertEquals("failure", MediaJoinMetrics.outcome(false));
        assertEquals("unknown", MediaJoinMetrics.outcome("token=x"));
        assertEquals("lt_100ms", MediaJoinMetrics.durationBucket(50L));
        assertEquals("100_500ms", MediaJoinMetrics.durationBucket(250L));
        assertEquals("1_3s", MediaJoinMetrics.durationBucket(2000L));
        assertEquals("ge_10s", MediaJoinMetrics.durationBucket(15_000L));
        assertEquals("HOST", MediaJoinMetrics.candidateType(IceCandidateType.HOST));
        assertEquals("RELAY", MediaJoinMetrics.candidateType("relay"));
        assertEquals("unknown", MediaJoinMetrics.candidateType("alias=x"));
        assertTrue(MediaJoinMetrics.isForbiddenLabelValue("1500"));
        assertTrue(MediaJoinMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(MediaJoinMetrics.isForbiddenLabelValue("success"));
        assertFalse(MediaJoinMetrics.isForbiddenLabelValue("1_3s"));
        assertFalse(MediaJoinMetrics.isForbiddenLabelValue("HOST"));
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
