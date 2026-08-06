package com.minduel.matchmaking.observability;

import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalResult;
import com.minduel.matchmaking.application.CandidateRetrievalService.RetrievalStrategy;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link MatchCandidatesMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016 /
 * NFR-037). Never tags account IDs, affinity vectors or raw candidate counts.
 */
@Service
public final class MatchCandidatesMetricService {
    private final MeterRegistry registry;

    public MatchCandidatesMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String candidateCountBucket, String retrievalMode, String latencyBucket) {
        String countLabel = safeCountBucket(candidateCountBucket);
        String modeLabel = MatchCandidatesMetrics.retrievalMode(retrievalMode);
        String latencyLabel = safeLatencyBucket(latencyBucket);

        Tags tags = Tags.of(
                MatchCandidatesMetrics.LABEL_CANDIDATE_COUNT_BUCKET,
                countLabel,
                MatchCandidatesMetrics.LABEL_RETRIEVAL_MODE,
                modeLabel,
                MatchCandidatesMetrics.LABEL_LATENCY,
                latencyLabel);
        Counter.builder(MatchCandidatesMetrics.METRIC_NAME)
                .description("Match candidate retrieval samples")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(long candidateCount, RetrievalStrategy strategy, long elapsedMillis) {
        record(
                MatchCandidatesMetrics.candidateCountBucket(candidateCount),
                MatchCandidatesMetrics.retrievalMode(strategy),
                MatchCandidatesMetrics.latencyBucket(elapsedMillis));
    }

    public void record(RetrievalResult result, long elapsedMillis) {
        Objects.requireNonNull(result, "result");
        long count = result.candidates() != null ? result.candidates().size() : 0L;
        record(count, result.strategy(), elapsedMillis);
    }

    private static String safeCountBucket(String raw) {
        if (raw == null || raw.isBlank() || MatchCandidatesMetrics.isForbiddenLabelValue(raw)) {
            return MatchCandidatesMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "0", "1_10", "11_50", "51_100", "101_1000", "1001_10000", "10000_plus", "unknown" -> raw;
            default -> MatchCandidatesMetrics.UNKNOWN;
        };
    }

    private static String safeLatencyBucket(String raw) {
        if (raw == null || raw.isBlank() || MatchCandidatesMetrics.isForbiddenLabelValue(raw)) {
            return MatchCandidatesMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "lt_10ms", "10_50ms", "50_100ms", "100_250ms", "250_1000ms", "ge_1000ms", "unknown" -> raw;
            default -> MatchCandidatesMetrics.UNKNOWN;
        };
    }
}
