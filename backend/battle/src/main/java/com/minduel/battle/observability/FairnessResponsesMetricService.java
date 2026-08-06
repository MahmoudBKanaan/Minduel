package com.minduel.battle.observability;

import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.observability.FairnessResponsesMetrics.Aggregate;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link FairnessResponsesMetrics#METRIC_NAME} with FAIR / UNFAIR / NO_RESPONSE aggregate
 * labels only (KB NFR-016 / NFR-037).
 */
@Service
public final class FairnessResponsesMetricService {
    private final MeterRegistry registry;

    public FairnessResponsesMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(Aggregate aggregate) {
        Map<String, String> flags = FairnessResponsesMetrics.aggregateTags(aggregate);
        Tags tags = Tags.empty();
        for (Map.Entry<String, String> e : flags.entrySet()) {
            tags = tags.and(e.getKey(), e.getValue());
        }
        Counter.builder(FairnessResponsesMetrics.METRIC_NAME)
                .description("Fairness response aggregates (FAIR / UNFAIR / NO_RESPONSE only)")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(String verdict) {
        record(FairnessResponsesMetrics.aggregate(verdict));
    }

    public void record(FairnessResponse.Verdict verdict) {
        record(FairnessResponsesMetrics.aggregate(verdict));
    }

    public void recordFair() {
        record(Aggregate.FAIR);
    }

    public void recordUnfair() {
        record(Aggregate.UNFAIR);
    }

    public void recordNoResponse() {
        record(Aggregate.NO_RESPONSE);
    }
}
