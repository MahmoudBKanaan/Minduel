package com.minduel.common.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;

/**
 * Instruments {@link RedisOperationsMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016 /
 * NFR-037). Framework-agnostic so {@code minduel-common} remains free of Spring stereotypes. Never
 * tags Redis keys or account material.
 */
public final class RedisOperationsMetricService {
    private final MeterRegistry registry;

    public RedisOperationsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String commandFamily, String result, String latencyBucket) {
        String family = RedisOperationsMetrics.commandFamily(commandFamily);
        String resultLabel = RedisOperationsMetrics.result(result);
        String latency = safeLatency(latencyBucket);

        Tags tags = Tags.of(
                RedisOperationsMetrics.LABEL_COMMAND_FAMILY,
                family,
                RedisOperationsMetrics.LABEL_RESULT,
                resultLabel,
                RedisOperationsMetrics.LABEL_LATENCY,
                latency);
        Counter.builder(RedisOperationsMetrics.METRIC_NAME)
                .description("Redis operation samples by command family, result and latency bucket")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(String commandOrFamily, boolean success, long elapsedMillis) {
        record(
                RedisOperationsMetrics.commandFamily(commandOrFamily),
                RedisOperationsMetrics.result(success),
                RedisOperationsMetrics.latencyBucket(elapsedMillis));
    }

    private static String safeLatency(String raw) {
        if (raw == null || raw.isBlank() || RedisOperationsMetrics.isForbiddenLabelValue(raw)) {
            return RedisOperationsMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "lt_1ms", "1_5ms", "5_20ms", "20_50ms", "50_100ms", "ge_100ms", "unknown" -> raw;
            default -> RedisOperationsMetrics.UNKNOWN;
        };
    }
}
