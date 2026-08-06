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
 * Ticket 2085: emit representative {@code media.quality} events and assert the allowed label set
 * (packet-loss / jitter / RTT buckets and TURN usage) and absence of prohibited values (KB NFR-016 /
 * NFR-037).
 */
class MediaQualityMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "battleId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "rttMilliseconds",
            "jitterMilliseconds",
            "packetLossRatio",
            "audio");

    private SimpleMeterRegistry registry;
    private MediaQualityMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new MediaQualityMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("media.quality", MediaQualityMetrics.METRIC_NAME);
        assertEquals(
                Set.of("packet_loss_bucket", "jitter_bucket", "rtt_bucket", "turn_usage"),
                MediaQualityMetrics.ALLOWED_LABELS);
        assertFalse(MediaQualityMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record(0.0, 5.0, 40, IceCandidateType.HOST);
        service.record(0.005, 15.0, 80, IceCandidateType.SRFLX);
        service.record(0.03, 40.0, 150, IceCandidateType.PRFLX);
        service.record(0.08, 75.0, 250, IceCandidateType.RELAY);
        service.record(0.30, 120.0, 500, IceCandidateType.RELAY);
        service.record(null, null, null, IceCandidateType.UNKNOWN);

        service.record("token=abc", "alias=Shadow", "report_note=x", "account_id=1");
        service.record("0.42", "85", "250", "yes");
        service.record("1_5pct", "10_30ms", "50_100ms", "no");
        service.record("0", "lt_10ms", "lt_50ms", "yes");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(MediaQualityMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(MediaQualityMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(MediaQualityMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("audio"), tag.toString());
                if (MediaQualityMetrics.LABEL_TURN_USAGE.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("yes|no|unknown"), tag.toString());
                }
                if (MediaQualityMetrics.LABEL_PACKET_LOSS_BUCKET.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("0|0_1pct|1_5pct|5_10pct|10_25pct|25pct_plus|unknown"),
                            tag.toString());
                }
                if (MediaQualityMetrics.LABEL_JITTER_BUCKET.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("lt_10ms|10_30ms|30_50ms|50_100ms|ge_100ms|unknown"),
                            tag.toString());
                }
                if (MediaQualityMetrics.LABEL_RTT_BUCKET.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("lt_50ms|50_100ms|100_200ms|200_400ms|ge_400ms|unknown"),
                            tag.toString());
                }
            }
        }
    }

    @Test
    void bucketsAndTurnUsageAreLowCardinality() {
        assertEquals("0", MediaQualityMetrics.packetLossBucket(0.0));
        assertEquals("0_1pct", MediaQualityMetrics.packetLossBucket(0.01));
        assertEquals("1_5pct", MediaQualityMetrics.packetLossBucket(0.04));
        assertEquals("25pct_plus", MediaQualityMetrics.packetLossBucket(0.5));
        assertEquals("unknown", MediaQualityMetrics.packetLossBucket(-0.1));

        assertEquals("lt_10ms", MediaQualityMetrics.jitterBucket(3.0));
        assertEquals("ge_100ms", MediaQualityMetrics.jitterBucket(150.0));
        assertEquals("lt_50ms", MediaQualityMetrics.rttBucket(20));
        assertEquals("ge_400ms", MediaQualityMetrics.rttBucket(500));

        assertEquals("no", MediaQualityMetrics.turnUsage(IceCandidateType.HOST));
        assertEquals("yes", MediaQualityMetrics.turnUsage(IceCandidateType.RELAY));
        assertEquals("unknown", MediaQualityMetrics.turnUsage(IceCandidateType.UNKNOWN));
        assertEquals("yes", MediaQualityMetrics.turnUsage("turn"));
        assertEquals("unknown", MediaQualityMetrics.turnUsage("token=x"));

        assertTrue(MediaQualityMetrics.isForbiddenLabelValue("250"));
        assertTrue(MediaQualityMetrics.isForbiddenLabelValue("0.08"));
        assertTrue(MediaQualityMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(MediaQualityMetrics.isForbiddenLabelValue("1_5pct"));
        assertFalse(MediaQualityMetrics.isForbiddenLabelValue("yes"));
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
