package com.minduel.battle.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link WebsocketConnectionsMetrics#METRIC_NAME} with allow-listed labels only (KB
 * NFR-016 / NFR-037).
 */
@Service
public final class WebsocketConnectionsMetricService {
    private final MeterRegistry registry;

    public WebsocketConnectionsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /**
     * Records a connection lifecycle sample. Values are sanitised; prohibited material never becomes
     * a tag value.
     */
    public void record(String state, String closeReason, String schemaVersion) {
        String stateLabel = WebsocketConnectionsMetrics.state(state);
        String reasonLabel = WebsocketConnectionsMetrics.closeReason(closeReason);
        String schemaLabel = WebsocketConnectionsMetrics.schemaVersion(schemaVersion);

        Tags tags = Tags.of(
                WebsocketConnectionsMetrics.LABEL_STATE,
                stateLabel,
                WebsocketConnectionsMetrics.LABEL_CLOSE_REASON,
                reasonLabel,
                WebsocketConnectionsMetrics.LABEL_SCHEMA_VERSION,
                schemaLabel);
        Counter.builder(WebsocketConnectionsMetrics.METRIC_NAME)
                .description("WebSocket connection lifecycle samples")
                .tags(tags)
                .register(registry)
                .increment();
    }
}
