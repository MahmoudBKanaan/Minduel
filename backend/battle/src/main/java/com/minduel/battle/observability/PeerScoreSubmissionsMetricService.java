package com.minduel.battle.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link PeerScoreSubmissionsMetrics#METRIC_NAME} with allow-listed labels only (KB
 * NFR-016 / NFR-037). Never tags account IDs, participant IDs or battle IDs.
 */
@Service
public final class PeerScoreSubmissionsMetricService {
    private final MeterRegistry registry;

    public PeerScoreSubmissionsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String scoreBucket, String ackLatencyBucket) {
        String scoreLabel = safeScoreBucket(scoreBucket);
        String latencyLabel = safeAckLatency(ackLatencyBucket);

        Tags tags = Tags.of(
                PeerScoreSubmissionsMetrics.LABEL_SCORE_BUCKET,
                scoreLabel,
                PeerScoreSubmissionsMetrics.LABEL_ACK_LATENCY,
                latencyLabel);
        Counter.builder(PeerScoreSubmissionsMetrics.METRIC_NAME)
                .description("Peer score submission samples")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(int score, long ackElapsedMillis) {
        record(
                PeerScoreSubmissionsMetrics.scoreBucket(score),
                PeerScoreSubmissionsMetrics.ackLatencyBucket(ackElapsedMillis));
    }

    private static String safeScoreBucket(String raw) {
        if (raw == null || raw.isBlank() || PeerScoreSubmissionsMetrics.isForbiddenLabelValue(raw)) {
            return PeerScoreSubmissionsMetrics.UNKNOWN;
        }
        if (raw.matches("^(10|[0-9])$") || PeerScoreSubmissionsMetrics.UNKNOWN.equals(raw)) {
            return raw;
        }
        return PeerScoreSubmissionsMetrics.UNKNOWN;
    }

    private static String safeAckLatency(String raw) {
        if (raw == null || raw.isBlank() || PeerScoreSubmissionsMetrics.isForbiddenLabelValue(raw)) {
            return PeerScoreSubmissionsMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "lt_10ms", "10_50ms", "50_100ms", "100_250ms", "250_1000ms", "ge_1000ms", "unknown" -> raw;
            default -> PeerScoreSubmissionsMetrics.UNKNOWN;
        };
    }
}
