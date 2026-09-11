package com.minduel.battle.observability;

import com.minduel.battle.domain.BattleState;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link BattleActiveMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016 /
 * NFR-037). Never tags participant IDs, account IDs or battle IDs.
 */
@Service
public final class BattleActiveMetricService {
    private final MeterRegistry registry;

    public BattleActiveMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String state, String round) {
        String stateLabel = BattleActiveMetrics.state(state);
        String roundLabel = safeRound(round);

        Tags tags = Tags.of(BattleActiveMetrics.LABEL_STATE, stateLabel, BattleActiveMetrics.LABEL_ROUND, roundLabel);
        Counter.builder(BattleActiveMetrics.METRIC_NAME)
                .description("Active battle samples by state and round")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(BattleState state, Integer roundNumber) {
        record(BattleActiveMetrics.state(state), BattleActiveMetrics.round(roundNumber));
    }

    public void record(BattleState state, int roundNumber) {
        record(state, Integer.valueOf(roundNumber));
    }

    private static String safeRound(String raw) {
        if (raw == null || raw.isBlank() || BattleActiveMetrics.isForbiddenLabelValue(raw)) {
            // Distinguish missing pre-round from forbidden material.
            if (raw == null || raw.isBlank() || BattleActiveMetrics.ROUND_NONE.equalsIgnoreCase(raw)) {
                return BattleActiveMetrics.ROUND_NONE;
            }
            return BattleActiveMetrics.UNKNOWN;
        }
        if (BattleActiveMetrics.ROUND_NONE.equalsIgnoreCase(raw)) {
            return BattleActiveMetrics.ROUND_NONE;
        }
        if (raw.matches("^[1-9]$|^10$")) {
            return raw;
        }
        return BattleActiveMetrics.UNKNOWN;
    }
}
