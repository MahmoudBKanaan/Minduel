package com.minduel.matchmaking.observability;

import com.minduel.matchmaking.observability.MatchReservationsMetrics.Outcome;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link MatchReservationsMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016
 * / NFR-037). Never tags account IDs, match IDs, vectors or free-text reasons.
 */
@Service
public final class MatchReservationsMetricService {
    private final MeterRegistry registry;

    public MatchReservationsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(Outcome outcome) {
        Map<String, String> flags = MatchReservationsMetrics.outcomeTags(outcome);
        Tags tags = Tags.empty();
        for (Map.Entry<String, String> e : flags.entrySet()) {
            tags = tags.and(e.getKey(), e.getValue());
        }
        Counter.builder(MatchReservationsMetrics.METRIC_NAME)
                .description("Match reservation lifecycle samples")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(String outcomeName) {
        record(MatchReservationsMetrics.outcome(outcomeName));
    }

    public void recordCreated() {
        record(Outcome.CREATED);
    }

    public void recordAccepted() {
        record(Outcome.ACCEPTED);
    }

    public void recordDeclined() {
        record(Outcome.DECLINED);
    }

    public void recordExpired() {
        record(Outcome.EXPIRED);
    }

    public void recordConflict() {
        record(Outcome.CONFLICT);
    }
}
