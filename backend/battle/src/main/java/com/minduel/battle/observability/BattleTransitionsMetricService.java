package com.minduel.battle.observability;

import com.minduel.battle.domain.BattleState;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link BattleTransitionsMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016
 * / NFR-037).
 */
@Service
public final class BattleTransitionsMetricService {
    private final MeterRegistry registry;

    public BattleTransitionsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String from, String to, String outcome, String latencyBucket) {
        String fromLabel = BattleTransitionsMetrics.stateLabel(from);
        String toLabel = BattleTransitionsMetrics.stateLabel(to);
        String outcomeLabel = BattleTransitionsMetrics.outcome(outcome);
        String latencyLabel = safeLatency(latencyBucket);

        Tags tags = Tags.of(
                BattleTransitionsMetrics.LABEL_FROM,
                fromLabel,
                BattleTransitionsMetrics.LABEL_TO,
                toLabel,
                BattleTransitionsMetrics.LABEL_OUTCOME,
                outcomeLabel,
                BattleTransitionsMetrics.LABEL_LATENCY,
                latencyLabel);
        Counter.builder(BattleTransitionsMetrics.METRIC_NAME)
                .description("Battle state transition samples")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(BattleState from, BattleState to, boolean accepted, long elapsedMillis) {
        record(
                BattleTransitionsMetrics.stateLabel(from),
                BattleTransitionsMetrics.stateLabel(to),
                BattleTransitionsMetrics.outcome(accepted),
                BattleTransitionsMetrics.latencyBucket(elapsedMillis));
    }

    private static String safeLatency(String raw) {
        if (raw == null || raw.isBlank() || BattleTransitionsMetrics.isForbiddenLabelValue(raw)) {
            return BattleTransitionsMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "lt_10ms", "10_50ms", "50_100ms", "100_250ms", "250_1000ms", "ge_1000ms", "unknown" -> raw;
            default -> BattleTransitionsMetrics.UNKNOWN;
        };
    }
}
