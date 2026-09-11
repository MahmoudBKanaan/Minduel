package com.minduel.matchmaking.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalStrategy;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2069: emit representative {@code match.candidates} events and assert the allowed label set
 * and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class MatchCandidatesMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "seekerAccountId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "candidate_count",
            "latency_ms",
            "elapsed_ms");

    private SimpleMeterRegistry registry;
    private MatchCandidatesMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new MatchCandidatesMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("match.candidates", MatchCandidatesMetrics.METRIC_NAME);
        assertEquals(
                Set.of("candidate_count_bucket", "retrieval_mode", "latency"), MatchCandidatesMetrics.ALLOWED_LABELS);
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record(0, RetrievalStrategy.EXACT_SCAN, 5);
        service.record(8, RetrievalStrategy.EXACT_SCAN, 40);
        service.record(75, RetrievalStrategy.APPROXIMATE_HNSW_THEN_EXACT_RERANK, 120);
        service.record(500, RetrievalStrategy.APPROXIMATE_HNSW_THEN_EXACT_RERANK, 800);
        service.record(15_000, RetrievalStrategy.APPROXIMATE_HNSW_THEN_EXACT_RERANK, 1500);

        service.record("token=abc", "alias=Shadow", "report_note=private");
        service.record("1_10", "account_id=550e8400-e29b-41d4-a716-446655440000", "42");
        service.record("51_100", "EXACT_SCAN", "50_100ms");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(MatchCandidatesMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(MatchCandidatesMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(MatchCandidatesMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                if (MatchCandidatesMetrics.LABEL_LATENCY.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("lt_10ms|10_50ms|50_100ms|100_250ms|250_1000ms|ge_1000ms|unknown"),
                            tag.toString());
                }
                if (MatchCandidatesMetrics.LABEL_CANDIDATE_COUNT_BUCKET.equals(tag.getKey())) {
                    assertTrue(
                            tag.getValue().matches("0|1_10|11_50|51_100|101_1000|1001_10000|10000_plus|unknown"),
                            tag.toString());
                }
            }
        }
    }

    @Test
    void countAndLatencyAreBucketedNotRaw() {
        assertEquals("0", MatchCandidatesMetrics.candidateCountBucket(0L));
        assertEquals("1_10", MatchCandidatesMetrics.candidateCountBucket(3L));
        assertEquals("11_50", MatchCandidatesMetrics.candidateCountBucket(25L));
        assertEquals("51_100", MatchCandidatesMetrics.candidateCountBucket(100L));
        assertEquals("101_1000", MatchCandidatesMetrics.candidateCountBucket(250L));
        assertEquals("1001_10000", MatchCandidatesMetrics.candidateCountBucket(5_000L));
        assertEquals("10000_plus", MatchCandidatesMetrics.candidateCountBucket(20_000L));
        assertEquals("unknown", MatchCandidatesMetrics.candidateCountBucket(-1L));

        assertEquals("lt_10ms", MatchCandidatesMetrics.latencyBucket(2L));
        assertEquals("10_50ms", MatchCandidatesMetrics.latencyBucket(25L));
        assertEquals("ge_1000ms", MatchCandidatesMetrics.latencyBucket(2_000L));

        assertTrue(MatchCandidatesMetrics.isForbiddenLabelValue("42"));
        assertTrue(MatchCandidatesMetrics.isForbiddenLabelValue("1500"));
        assertTrue(MatchCandidatesMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(MatchCandidatesMetrics.isForbiddenLabelValue("1_10"));
        assertFalse(MatchCandidatesMetrics.isForbiddenLabelValue("lt_10ms"));
    }

    @Test
    void retrievalModeIsAllowListed() {
        assertEquals("EXACT_SCAN", MatchCandidatesMetrics.retrievalMode(RetrievalStrategy.EXACT_SCAN));
        assertEquals(
                "APPROXIMATE_HNSW_THEN_EXACT_RERANK",
                MatchCandidatesMetrics.retrievalMode(RetrievalStrategy.APPROXIMATE_HNSW_THEN_EXACT_RERANK));
        assertEquals("EXACT_SCAN", MatchCandidatesMetrics.retrievalMode("exact"));
        assertEquals("unknown", MatchCandidatesMetrics.retrievalMode("token=secret"));
        assertEquals("unknown", MatchCandidatesMetrics.retrievalMode("affinity_vector=[0.1]"));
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
