package com.minduel.battle.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.common.json.StrictObjectMapperConfig;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Registers and seeds versioned {@link BattleTimerConfiguration} (KB §14.2). */
public final class BattleTimerConfigurationSupport {
    private BattleTimerConfigurationSupport() {}

    public static JsonNode schema(ObjectMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        ObjectNode root = mapper.createObjectNode();
        root.put("type", "object");
        root.putArray("required")
                .add(BattleTimerConfiguration.PROPERTY_MATCH_ACCEPTANCE_SECONDS)
                .add(BattleTimerConfiguration.PROPERTY_AUDIO_CONNECTION_SECONDS)
                .add(BattleTimerConfiguration.PROPERTY_ANSWER_TURN_SECONDS)
                .add(BattleTimerConfiguration.PROPERTY_PEER_SCORE_SUBMISSION_SECONDS)
                .add(BattleTimerConfiguration.PROPERTY_FAIRNESS_RESPONSE_SECONDS)
                .add(BattleTimerConfiguration.PROPERTY_DISCUSSION_SOFT_SECONDS)
                .add(BattleTimerConfiguration.PROPERTY_NEXT_ROUND_READINESS_SECONDS)
                .add(BattleTimerConfiguration.PROPERTY_DISCONNECT_GRACE_SECONDS);
        ObjectNode properties = root.putObject("properties");
        intProperty(
                properties,
                BattleTimerConfiguration.PROPERTY_MATCH_ACCEPTANCE_SECONDS,
                "Match acceptance lease seconds; release unless both accepted");
        intProperty(
                properties,
                BattleTimerConfiguration.PROPERTY_AUDIO_CONNECTION_SECONDS,
                "Audio connection seconds before recovery UI");
        intProperty(
                properties,
                BattleTimerConfiguration.PROPERTY_ANSWER_TURN_SECONDS,
                "Answer turn seconds; warn at 75s; timeout records no-answer score 0");
        intProperty(
                properties,
                BattleTimerConfiguration.PROPERTY_PEER_SCORE_SUBMISSION_SECONDS,
                "Peer-score submission seconds; remind +15s; then unresponsive without fabricated score");
        intProperty(
                properties,
                BattleTimerConfiguration.PROPERTY_FAIRNESS_RESPONSE_SECONDS,
                "Fairness response seconds; timeout records NO_RESPONSE and no strike");
        intProperty(
                properties,
                BattleTimerConfiguration.PROPERTY_DISCUSSION_SOFT_SECONDS,
                "Discussion soft seconds; mutual extension up to absolute maximum 180 seconds");
        intProperty(
                properties,
                BattleTimerConfiguration.PROPERTY_NEXT_ROUND_READINESS_SECONDS,
                "Next-round readiness seconds; remind then unresponsive; no strike");
        intProperty(
                properties,
                BattleTimerConfiguration.PROPERTY_DISCONNECT_GRACE_SECONDS,
                "Disconnect grace seconds; retain state and permit reconnect/replay");
        return root;
    }

    private static void intProperty(ObjectNode properties, String name, String description) {
        properties
                .putObject(name)
                .put("type", "integer")
                .put("minimum", 1)
                .put("maximum", 600)
                .put("description", description);
    }

    public static void register(TypedRuntimeConfiguration runtime) {
        register(runtime, StrictObjectMapperConfig.commandObjectMapper());
    }

    public static void register(TypedRuntimeConfiguration runtime, ObjectMapper mapper) {
        Objects.requireNonNull(runtime, "runtime");
        Objects.requireNonNull(mapper, "mapper");
        BattleTimerConfiguration defaults = BattleTimerConfiguration.initialDefaults();
        runtime.registerSchemaWithDefault(
                BattleTimerConfiguration.CONFIG_KEY,
                BattleTimerConfiguration.SCHEMA_VERSION,
                BattleTimerConfiguration.class,
                schema(mapper),
                defaults);
        try {
            ObjectNode doc = mapper.createObjectNode();
            doc.put(
                    BattleTimerConfiguration.PROPERTY_MATCH_ACCEPTANCE_SECONDS,
                    BattleTimerConfiguration.MATCH_ACCEPTANCE_SECONDS);
            doc.put(
                    BattleTimerConfiguration.PROPERTY_AUDIO_CONNECTION_SECONDS,
                    BattleTimerConfiguration.AUDIO_CONNECTION_SECONDS);
            doc.put(
                    BattleTimerConfiguration.PROPERTY_ANSWER_TURN_SECONDS,
                    BattleTimerConfiguration.ANSWER_TURN_SECONDS);
            doc.put(
                    BattleTimerConfiguration.PROPERTY_PEER_SCORE_SUBMISSION_SECONDS,
                    BattleTimerConfiguration.PEER_SCORE_SUBMISSION_SECONDS);
            doc.put(
                    BattleTimerConfiguration.PROPERTY_FAIRNESS_RESPONSE_SECONDS,
                    BattleTimerConfiguration.FAIRNESS_RESPONSE_SECONDS);
            doc.put(
                    BattleTimerConfiguration.PROPERTY_DISCUSSION_SOFT_SECONDS,
                    BattleTimerConfiguration.DISCUSSION_SOFT_SECONDS);
            doc.put(
                    BattleTimerConfiguration.PROPERTY_NEXT_ROUND_READINESS_SECONDS,
                    BattleTimerConfiguration.NEXT_ROUND_READINESS_SECONDS);
            doc.put(
                    BattleTimerConfiguration.PROPERTY_DISCONNECT_GRACE_SECONDS,
                    BattleTimerConfiguration.DISCONNECT_GRACE_SECONDS);
            runtime.putDocument(
                    BattleTimerConfiguration.CONFIG_KEY,
                    BattleTimerConfiguration.SCHEMA_VERSION,
                    mapper.writeValueAsString(doc));
        } catch (Exception ex) {
            throw new IllegalStateException("failed to seed battle timer configuration", ex);
        }
    }

    public static BattleTimerConfiguration load(TypedRuntimeConfiguration runtime) {
        Objects.requireNonNull(runtime, "runtime");
        return runtime.get(
                BattleTimerConfiguration.CONFIG_KEY,
                BattleTimerConfiguration.SCHEMA_VERSION,
                BattleTimerConfiguration.class);
    }

    public static Map<String, Object> toRuntimeEnvelope(BattleTimerConfiguration config) {
        Objects.requireNonNull(config, "config");
        Map<String, Object> value = new LinkedHashMap<>();
        value.put(BattleTimerConfiguration.PROPERTY_MATCH_ACCEPTANCE_SECONDS, config.matchAcceptanceSeconds());
        value.put(BattleTimerConfiguration.PROPERTY_AUDIO_CONNECTION_SECONDS, config.audioConnectionSeconds());
        value.put(BattleTimerConfiguration.PROPERTY_ANSWER_TURN_SECONDS, config.answerTurnSeconds());
        value.put(BattleTimerConfiguration.PROPERTY_PEER_SCORE_SUBMISSION_SECONDS, config.peerScoreSubmissionSeconds());
        value.put(BattleTimerConfiguration.PROPERTY_FAIRNESS_RESPONSE_SECONDS, config.fairnessResponseSeconds());
        value.put(BattleTimerConfiguration.PROPERTY_DISCUSSION_SOFT_SECONDS, config.discussionSoftSeconds());
        value.put(BattleTimerConfiguration.PROPERTY_NEXT_ROUND_READINESS_SECONDS, config.nextRoundReadinessSeconds());
        value.put(BattleTimerConfiguration.PROPERTY_DISCONNECT_GRACE_SECONDS, config.disconnectGraceSeconds());
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("type", BattleTimerConfiguration.TYPE_NAME);
        envelope.put("value", value);
        envelope.put("schemaVersion", BattleTimerConfiguration.SCHEMA_VERSION);
        envelope.put("battleRuleVersion", BattleTimerConfiguration.BATTLE_RULE_VERSION);
        return Map.copyOf(envelope);
    }
}
