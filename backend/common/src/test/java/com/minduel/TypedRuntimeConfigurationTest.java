package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.common.config.TypedRuntimeConfiguration.ConfigurationError;
import com.minduel.common.config.TypedRuntimeConfiguration.ConfigurationException;
import com.minduel.common.json.StrictObjectMapperConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TypedRuntimeConfigurationTest {

    private final ObjectMapper mapper = StrictObjectMapperConfig.commandObjectMapper();
    private TypedRuntimeConfiguration config;

    public record MatchmakingConfig(int maxQueueSize, String mode) {}

    @BeforeEach
    void setUp() {
        config = new TypedRuntimeConfiguration(mapper);
        ObjectNode schema = mapper.createObjectNode();
        schema.put("type", "object");
        schema.putArray("required").add("maxQueueSize").add("mode");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("maxQueueSize").put("type", "integer");
        ObjectNode mode = properties.putObject("mode");
        mode.put("type", "string");
        mode.putArray("enum").add("random").add("competition");

        config.registerSchema("matchmaking.limits", 2, MatchmakingConfig.class, schema);
    }

    @Test
    void unknownKeyFails() {
        ConfigurationException ex = assertThrows(
                ConfigurationException.class,
                () -> config.get("does.not.exist", 2, MatchmakingConfig.class));
        assertEquals(ConfigurationError.UNKNOWN_KEY, ex.error());
    }

    @Test
    void wrongTypeFails() {
        config.putDocument("matchmaking.limits", 2, "{\"maxQueueSize\":10,\"mode\":\"random\"}");
        ConfigurationException ex = assertThrows(
                ConfigurationException.class,
                () -> config.get("matchmaking.limits", 2, String.class));
        assertEquals(ConfigurationError.WRONG_TYPE, ex.error());
    }

    @Test
    void staleVersionFailsWithoutDefault() {
        ConfigurationException ex = assertThrows(
                ConfigurationException.class,
                () -> config.get("matchmaking.limits", 1, MatchmakingConfig.class));
        assertEquals(ConfigurationError.STALE_VERSION, ex.error());

        ConfigurationException putStale = assertThrows(
                ConfigurationException.class,
                () -> config.putDocument(
                        "matchmaking.limits", 1, "{\"maxQueueSize\":10,\"mode\":\"random\"}"));
        assertEquals(ConfigurationError.STALE_VERSION, putStale.error());
    }

    @Test
    void safeDefaultReturnedWhenDocumentMissingOrStale() {
        ObjectNode schema = mapper.createObjectNode();
        schema.put("type", "object");
        schema.putArray("required").add("maxQueueSize").add("mode");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("maxQueueSize").put("type", "integer");
        properties.putObject("mode").put("type", "string");

        MatchmakingConfig fallback = new MatchmakingConfig(25, "random");
        config.registerSchemaWithDefault(
                "matchmaking.limits.safe", 3, MatchmakingConfig.class, schema, fallback);

        MatchmakingConfig missing = config.get("matchmaking.limits.safe", 3, MatchmakingConfig.class);
        assertEquals(fallback, missing);

        MatchmakingConfig stale = config.get("matchmaking.limits.safe", 1, MatchmakingConfig.class);
        assertEquals(fallback, stale);
        assertTrue(config.minimumVersion("matchmaking.limits.safe").orElseThrow() == 3);
    }

    @Test
    void loadsValidDocumentWhenKeyVersionAndTypeMatch() {
        config.putDocument(
                "matchmaking.limits", 2, "{\"maxQueueSize\":100,\"mode\":\"competition\"}");
        MatchmakingConfig loaded = config.get("matchmaking.limits", 2, MatchmakingConfig.class);
        assertEquals(100, loaded.maxQueueSize());
        assertEquals("competition", loaded.mode());
    }

    @Test
    void schemaRejectsWrongJsonTypesAndUnknownProperties() {
        ConfigurationException wrongFieldType = assertThrows(
                ConfigurationException.class,
                () -> config.putDocument(
                        "matchmaking.limits", 2, "{\"maxQueueSize\":\"big\",\"mode\":\"random\"}"));
        assertEquals(ConfigurationError.WRONG_TYPE, wrongFieldType.error());

        ConfigurationException unknownProp = assertThrows(
                ConfigurationException.class,
                () -> config.putDocument(
                        "matchmaking.limits",
                        2,
                        "{\"maxQueueSize\":1,\"mode\":\"random\",\"extra\":true}"));
        assertEquals(ConfigurationError.SCHEMA_VIOLATION, unknownProp.error());
    }
}
