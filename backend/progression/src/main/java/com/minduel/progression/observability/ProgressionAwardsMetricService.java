package com.minduel.progression.observability;

import com.minduel.progression.observability.ProgressionAwardsMetrics.Status;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link ProgressionAwardsMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016
 * / NFR-037). Never tags account IDs, battle IDs or raw XP totals.
 */
@Service
public final class ProgressionAwardsMetricService {
    private final MeterRegistry registry;

    public ProgressionAwardsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(Status status, String amountBucket) {
        Map<String, String> flags = ProgressionAwardsMetrics.statusTags(status);
        String amountLabel = safeAmountBucket(amountBucket);
        Tags tags = Tags.empty();
        for (Map.Entry<String, String> e : flags.entrySet()) {
            tags = tags.and(e.getKey(), e.getValue());
        }
        tags = tags.and(ProgressionAwardsMetrics.LABEL_AMOUNT_BUCKET, amountLabel);
        Counter.builder(ProgressionAwardsMetrics.METRIC_NAME)
                .description("Progression experience award samples")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(String status, BigDecimal amount) {
        record(ProgressionAwardsMetrics.status(status), ProgressionAwardsMetrics.amountBucket(amount));
    }

    public void record(Status status, BigDecimal amount) {
        record(status, ProgressionAwardsMetrics.amountBucket(amount));
    }

    private static String safeAmountBucket(String raw) {
        if (raw == null || raw.isBlank() || ProgressionAwardsMetrics.isForbiddenLabelValue(raw)) {
            return ProgressionAwardsMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "0", "0_0.25", "0.25_0.50", "0.50_0.75", "0.75_1.00", "unknown" -> raw;
            default -> ProgressionAwardsMetrics.UNKNOWN;
        };
    }
}
