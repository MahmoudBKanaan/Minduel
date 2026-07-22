package com.minduel.matchmaking.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.common.json.StrictObjectMapperConfig;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Registers versioned {@link CompatibilityThresholdConfiguration} in {@link
 * TypedRuntimeConfiguration}. Threshold magnitudes stay server-side only.
 */
public final class CompatibilityThresholdConfigurationSupport {
    private CompatibilityThresholdConfigurationSupport() {}

    public static JsonNode schema(ObjectMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        ObjectNode root = mapper.createObjectNode();
        root.put("type", "object");
        root.putArray("required")
                .add("initialMinPairScore")
                .add("intermediateMinPairScore")
                .add("minimumAfterWaitRelaxation");
        ObjectNode properties = root.putObject("properties");
        properties.putObject("initialMinPairScore").put("type", "number");
        properties.putObject("intermediateMinPairScore").put("type", "number");
        properties.putObject("minimumAfterWaitRelaxation").put("type", "number");
        return root;
    }

    public static void register(TypedRuntimeConfiguration runtime) {
        register(runtime, StrictObjectMapperConfig.commandObjectMapper());
    }

    public static void register(TypedRuntimeConfiguration runtime, ObjectMapper mapper) {
        Objects.requireNonNull(runtime, "runtime");
        Objects.requireNonNull(mapper, "mapper");
        CompatibilityThresholdConfiguration defaults =
                CompatibilityThresholdConfiguration.initialDefaults();
        runtime.registerSchemaWithDefault(
                CompatibilityThresholdConfiguration.CONFIG_KEY,
                CompatibilityThresholdConfiguration.SCHEMA_VERSION,
                CompatibilityThresholdConfiguration.class,
                schema(mapper),
                defaults);
        try {
            runtime.putDocument(
                    CompatibilityThresholdConfiguration.CONFIG_KEY,
                    CompatibilityThresholdConfiguration.SCHEMA_VERSION,
                    mapper.writeValueAsString(defaults));
        } catch (Exception ex) {
            throw new IllegalStateException("failed to seed compatibility thresholds", ex);
        }
    }

    public static CompatibilityThresholdConfiguration load(TypedRuntimeConfiguration runtime) {
        Objects.requireNonNull(runtime, "runtime");
        return runtime.get(
                CompatibilityThresholdConfiguration.CONFIG_KEY,
                CompatibilityThresholdConfiguration.SCHEMA_VERSION,
                CompatibilityThresholdConfiguration.class);
    }

    public static Map<String, Object> toRuntimeEnvelope(CompatibilityThresholdConfiguration config) {
        Objects.requireNonNull(config, "config");
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("initialMinPairScore", config.initialMinPairScore());
        value.put("intermediateMinPairScore", config.intermediateMinPairScore());
        value.put("minimumAfterWaitRelaxation", config.minimumAfterWaitRelaxation());
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("type", CompatibilityThresholdConfiguration.TYPE_NAME);
        envelope.put("value", value);
        envelope.put("schemaVersion", CompatibilityThresholdConfiguration.SCHEMA_VERSION);
        return Map.copyOf(envelope);
    }

    /**
     * Public-facing APIs must never embed these numeric thresholds in problem details or
     * eligibility messages.
     */
    public static void assertNotPubliclyDisclosed(String publicText) {
        if (publicText == null || publicText.isBlank()) {
            return;
        }
        String lower = publicText.toLowerCase();
        if (lower.contains("0.62")
                || lower.contains("0.55")
                || lower.contains("0.48")
                || lower.contains("threshold")
                || lower.contains("min pair score")
                || lower.contains("minimum pair score")) {
            throw new IllegalArgumentException(
                    "public text must not disclose pair-score thresholds");
        }
    }
}
