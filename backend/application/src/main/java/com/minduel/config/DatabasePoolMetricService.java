package com.minduel.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link DatabasePoolMetrics#METRIC_NAME} with allow-listed pool-state buckets only (KB
 * NFR-016 / NFR-037). Never tags JDBC URLs, credentials or account identifiers.
 */
@Service
public final class DatabasePoolMetricService {
    private final MeterRegistry registry;

    public DatabasePoolMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String active, String idle, String pending, String timeout) {
        String activeLabel = safeCount(active);
        String idleLabel = safeCount(idle);
        String pendingLabel = safeCount(pending);
        String timeoutLabel = DatabasePoolMetrics.timeout(timeout);

        Tags tags = Tags.of(
                DatabasePoolMetrics.LABEL_ACTIVE,
                activeLabel,
                DatabasePoolMetrics.LABEL_IDLE,
                idleLabel,
                DatabasePoolMetrics.LABEL_PENDING,
                pendingLabel,
                DatabasePoolMetrics.LABEL_TIMEOUT,
                timeoutLabel);
        Counter.builder(DatabasePoolMetrics.METRIC_NAME)
                .description("Database connection pool samples")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(int active, int idle, int pending, boolean timeout) {
        record(
                DatabasePoolMetrics.countBucket(active),
                DatabasePoolMetrics.countBucket(idle),
                DatabasePoolMetrics.countBucket(pending),
                DatabasePoolMetrics.timeout(timeout));
    }

    private static String safeCount(String raw) {
        if (raw == null || raw.isBlank() || DatabasePoolMetrics.isForbiddenLabelValue(raw)) {
            return DatabasePoolMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "0", "1_5", "6_20", "21_50", "50_plus", "unknown" -> raw;
            default -> DatabasePoolMetrics.UNKNOWN;
        };
    }
}
