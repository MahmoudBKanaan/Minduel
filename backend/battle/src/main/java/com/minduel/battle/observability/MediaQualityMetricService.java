package com.minduel.battle.observability;

import com.minduel.battle.application.media.MediaQualityEventService.IceCandidateType;
import com.minduel.battle.application.media.MediaQualityEventService.MediaQualitySample;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link MediaQualityMetrics#METRIC_NAME} with allow-listed bucket labels only (KB
 * NFR-016 / NFR-037). Never tags account IDs, battle IDs or media content.
 */
@Service
public final class MediaQualityMetricService {
    private final MeterRegistry registry;

    public MediaQualityMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String packetLossBucket, String jitterBucket, String rttBucket, String turnUsage) {
        String loss = safePacketLoss(packetLossBucket);
        String jitter = safeJitter(jitterBucket);
        String rtt = safeRtt(rttBucket);
        String turn = MediaQualityMetrics.turnUsage(turnUsage);

        Tags tags = Tags.of(
                MediaQualityMetrics.LABEL_PACKET_LOSS_BUCKET,
                loss,
                MediaQualityMetrics.LABEL_JITTER_BUCKET,
                jitter,
                MediaQualityMetrics.LABEL_RTT_BUCKET,
                rtt,
                MediaQualityMetrics.LABEL_TURN_USAGE,
                turn);
        Counter.builder(MediaQualityMetrics.METRIC_NAME)
                .description("Media quality samples by loss/jitter/RTT buckets and TURN usage")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(
            Double packetLossRatio,
            Double jitterMilliseconds,
            Integer rttMilliseconds,
            IceCandidateType iceCandidateType) {
        record(
                MediaQualityMetrics.packetLossBucket(packetLossRatio),
                MediaQualityMetrics.jitterBucket(jitterMilliseconds),
                MediaQualityMetrics.rttBucket(rttMilliseconds),
                MediaQualityMetrics.turnUsage(iceCandidateType));
    }

    public void record(MediaQualitySample sample) {
        Objects.requireNonNull(sample, "sample");
        record(
                sample.packetLossRatio(),
                sample.jitterMilliseconds(),
                sample.rttMilliseconds(),
                sample.iceCandidateType());
    }

    private static String safePacketLoss(String raw) {
        if (raw == null || raw.isBlank() || MediaQualityMetrics.isForbiddenLabelValue(raw)) {
            return MediaQualityMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "0", "0_1pct", "1_5pct", "5_10pct", "10_25pct", "25pct_plus", "unknown" -> raw;
            default -> MediaQualityMetrics.UNKNOWN;
        };
    }

    private static String safeJitter(String raw) {
        if (raw == null || raw.isBlank() || MediaQualityMetrics.isForbiddenLabelValue(raw)) {
            return MediaQualityMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "lt_10ms", "10_30ms", "30_50ms", "50_100ms", "ge_100ms", "unknown" -> raw;
            default -> MediaQualityMetrics.UNKNOWN;
        };
    }

    private static String safeRtt(String raw) {
        if (raw == null || raw.isBlank() || MediaQualityMetrics.isForbiddenLabelValue(raw)) {
            return MediaQualityMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "lt_50ms", "50_100ms", "100_200ms", "200_400ms", "ge_400ms", "unknown" -> raw;
            default -> MediaQualityMetrics.UNKNOWN;
        };
    }
}
