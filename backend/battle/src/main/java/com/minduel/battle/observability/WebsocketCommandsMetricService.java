package com.minduel.battle.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link WebsocketCommandsMetrics#METRIC_NAME} with allow-listed labels only (KB
 * NFR-016 / NFR-037).
 */
@Service
public final class WebsocketCommandsMetricService {
    private final MeterRegistry registry;

    public WebsocketCommandsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /**
     * Records a command dispatch sample. {@code elapsedMillis} is stored only as a latency
     * <em>bucket</em> label, never as a raw millisecond tag.
     */
    public void record(String commandType, String outcomeCode, long elapsedMillis) {
        String typeLabel = WebsocketCommandsMetrics.commandType(commandType);
        String outcomeLabel = WebsocketCommandsMetrics.outcomeCode(outcomeCode);
        String latencyLabel = WebsocketCommandsMetrics.latencyBucket(elapsedMillis);

        Tags tags = Tags.of(
                WebsocketCommandsMetrics.LABEL_COMMAND_TYPE,
                typeLabel,
                WebsocketCommandsMetrics.LABEL_OUTCOME_CODE,
                outcomeLabel,
                WebsocketCommandsMetrics.LABEL_LATENCY,
                latencyLabel);
        Counter.builder(WebsocketCommandsMetrics.METRIC_NAME)
                .description("WebSocket command dispatch samples")
                .tags(tags)
                .register(registry)
                .increment();
    }
}
