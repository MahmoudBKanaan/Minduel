package com.minduel.battle.observability;

import com.minduel.battle.application.media.MediaQualityEventService.IceCandidateType;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link MediaJoinMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016 /
 * NFR-037). Never tags account IDs, room keys or media payloads.
 */
@Service
public final class MediaJoinMetricService {
    private final MeterRegistry registry;

    public MediaJoinMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String outcome, String durationBucket, String candidateType) {
        String outcomeLabel = MediaJoinMetrics.outcome(outcome);
        String durationLabel = safeDuration(durationBucket);
        String candidateLabel = MediaJoinMetrics.candidateType(candidateType);

        Tags tags = Tags.of(
                MediaJoinMetrics.LABEL_OUTCOME,
                outcomeLabel,
                MediaJoinMetrics.LABEL_DURATION,
                durationLabel,
                MediaJoinMetrics.LABEL_CANDIDATE_TYPE,
                candidateLabel);
        Counter.builder(MediaJoinMetrics.METRIC_NAME)
                .description("Media join attempts by outcome, duration bucket and ICE candidate type")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(boolean success, long joinDurationMillis, IceCandidateType candidateType) {
        record(
                MediaJoinMetrics.outcome(success),
                MediaJoinMetrics.durationBucket(joinDurationMillis),
                MediaJoinMetrics.candidateType(candidateType));
    }

    private static String safeDuration(String raw) {
        if (raw == null || raw.isBlank() || MediaJoinMetrics.isForbiddenLabelValue(raw)) {
            return MediaJoinMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "lt_100ms", "100_500ms", "500_1000ms", "1_3s", "3_10s", "ge_10s", "unknown" -> raw;
            default -> MediaJoinMetrics.UNKNOWN;
        };
    }
}
