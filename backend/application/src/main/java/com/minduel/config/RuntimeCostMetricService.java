package com.minduel.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link RuntimeCostMetrics#METRIC_NAME} with allow-listed service category and cost
 * buckets only (KB NFR-016 / NFR-037). Never tags account IDs or raw currency amounts.
 */
@Service
public final class RuntimeCostMetricService {
    private final MeterRegistry registry;

    public RuntimeCostMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String serviceCategory, String costBucket) {
        String category = RuntimeCostMetrics.serviceCategory(serviceCategory);
        String cost = safeCostBucket(costBucket);

        Tags tags = Tags.of(
                RuntimeCostMetrics.LABEL_SERVICE_CATEGORY, category, RuntimeCostMetrics.LABEL_COST_BUCKET, cost);
        Counter.builder(RuntimeCostMetrics.METRIC_NAME)
                .description("Runtime cost samples by service/category and cost bucket")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(String serviceCategory, long relativeCostUnits) {
        record(
                RuntimeCostMetrics.serviceCategory(serviceCategory),
                RuntimeCostMetrics.costBucketFromUnits(relativeCostUnits));
    }

    private static String safeCostBucket(String raw) {
        if (raw == null || raw.isBlank() || RuntimeCostMetrics.isForbiddenLabelValue(raw)) {
            return RuntimeCostMetrics.UNKNOWN;
        }
        String mapped = RuntimeCostMetrics.costBucket(raw);
        return mapped;
    }
}
