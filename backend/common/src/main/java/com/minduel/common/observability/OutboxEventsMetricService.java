package com.minduel.common.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.time.Duration;
import java.util.Objects;

/**
 * Instruments {@link OutboxEventsMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016 /
 * NFR-037). Framework-agnostic so {@code minduel-common} remains free of Spring stereotypes.
 */
public final class OutboxEventsMetricService {
    private final MeterRegistry registry;

    public OutboxEventsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String type, String pendingAgeBucket, String retryCountBucket) {
        String typeLabel = OutboxEventsMetrics.type(type);
        String ageLabel = safePendingAge(pendingAgeBucket);
        String retryLabel = safeRetryCount(retryCountBucket);

        Tags tags = Tags.of(
                OutboxEventsMetrics.LABEL_TYPE,
                typeLabel,
                OutboxEventsMetrics.LABEL_PENDING_AGE,
                ageLabel,
                OutboxEventsMetrics.LABEL_RETRY_COUNT,
                retryLabel);
        Counter.builder(OutboxEventsMetrics.METRIC_NAME)
                .description("Transactional outbox event samples")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(String eventType, Duration pendingAge, int retryCount) {
        record(
                OutboxEventsMetrics.type(eventType),
                OutboxEventsMetrics.pendingAgeBucket(pendingAge),
                OutboxEventsMetrics.retryCountBucket(retryCount));
    }

    private static String safePendingAge(String raw) {
        if (raw == null || raw.isBlank() || OutboxEventsMetrics.isForbiddenLabelValue(raw)) {
            return OutboxEventsMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "0_1s", "1_10s", "10_60s", "1_5m", "5_15m", "15m_plus", "unknown" -> raw;
            default -> OutboxEventsMetrics.UNKNOWN;
        };
    }

    private static String safeRetryCount(String raw) {
        if (raw == null || raw.isBlank() || OutboxEventsMetrics.isForbiddenLabelValue(raw)) {
            return OutboxEventsMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "0", "1", "2_3", "4_7", "8_plus", "unknown" -> raw;
            default -> OutboxEventsMetrics.UNKNOWN;
        };
    }
}
