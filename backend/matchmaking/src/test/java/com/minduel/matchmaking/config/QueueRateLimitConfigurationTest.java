package com.minduel.matchmaking.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.common.json.StrictObjectMapperConfig;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class QueueRateLimitConfigurationTest {
    private final ObjectMapper mapper = StrictObjectMapperConfig.commandObjectMapper();

    @Test
    void initialDefaultsMatchKnowledgeBaseSection162() {
        QueueRateLimitConfiguration config = QueueRateLimitConfiguration.initialDefaults();
        assertEquals(20, config.queueJoin().maxActions());
        assertEquals(Duration.ofMinutes(10), config.queueJoinWindow());
        assertEquals(15, config.queueCancel().maxActions());
        assertEquals(Duration.ofMinutes(10), config.queueCancelWindow());
        assertEquals(5, config.matchDeclineOrTimeout().maxActions());
        assertEquals(Duration.ofHours(1), config.matchDeclineOrTimeoutWindow());
    }

    @Test
    void registersAndLoadsViaTypedRuntimeConfiguration() {
        TypedRuntimeConfiguration runtime = new TypedRuntimeConfiguration(mapper);
        QueueRateLimitConfigurationSupport.register(runtime, mapper);
        QueueRateLimitConfiguration loaded = QueueRateLimitConfigurationSupport.load(runtime);
        assertEquals(QueueRateLimitConfiguration.initialDefaults(), loaded);
        assertTrue(runtime.registeredMinimumVersions().containsKey(QueueRateLimitConfiguration.CONFIG_KEY));
    }

    @Test
    void initialJsonResourceMatchesTypedDefaults() throws Exception {
        try (InputStream in = getClass()
                .getResourceAsStream("/config/queue-rate-limits.initial.json")) {
            assertTrue(in != null, "initial JSON resource must exist on classpath");
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            QueueRateLimitConfiguration fromResource =
                    mapper.readValue(json, QueueRateLimitConfiguration.class);
            assertEquals(QueueRateLimitConfiguration.initialDefaults(), fromResource);
        }
    }

    @Test
    void runtimeEnvelopeRoundTrip() {
        QueueRateLimitConfiguration original = QueueRateLimitConfiguration.initialDefaults();
        Map<String, Object> envelope = QueueRateLimitConfigurationSupport.toRuntimeEnvelope(original);
        assertEquals(QueueRateLimitConfiguration.TYPE_NAME, envelope.get("type"));
        assertEquals(1, envelope.get("schemaVersion"));
        QueueRateLimitConfiguration restored =
                QueueRateLimitConfigurationSupport.fromRuntimeEnvelope(envelope);
        assertEquals(original, restored);
    }

    @Test
    void rejectsInvalidActionLimits() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new QueueRateLimitConfiguration.ActionLimit(0, 600));
        assertThrows(
                IllegalArgumentException.class,
                () -> new QueueRateLimitConfiguration.ActionLimit(20, 0));
    }

    @Test
    void rejectsWrongEnvelopeType() {
        assertThrows(
                IllegalArgumentException.class,
                () -> QueueRateLimitConfigurationSupport.fromRuntimeEnvelope(
                        Map.of("type", "Other", "value", Map.of())));
    }
}
