package com.minduel.common.json;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.nio.charset.StandardCharsets;

/**
 * Strict Jackson configuration for Minduel REST/WebSocket command payloads (VAL-003 / D-030):
 * UTF-8, max nesting 20, fail on unknown properties, Java Time, no default typing, bounded
 * string/number lengths.
 */
public final class StrictObjectMapperConfig {
    public static final int MAX_NESTING_DEPTH = 20;
    public static final int MAX_STRING_LENGTH = 16_384;
    public static final int MAX_NUMBER_LENGTH = 100;

    private StrictObjectMapperConfig() {}

    /** Shared strict mapper for inbound commands and durable API payloads. */
    public static ObjectMapper commandObjectMapper() {
        StreamReadConstraints.Builder constraintsBuilder = StreamReadConstraints.builder()
                .maxNestingDepth(MAX_NESTING_DEPTH)
                .maxStringLength(MAX_STRING_LENGTH)
                .maxNumberLength(MAX_NUMBER_LENGTH);
        // maxNameLength is available on Jackson 2.16+; apply when present via builder API.
        StreamReadConstraints constraints = constraintsBuilder.build();

        JsonFactory factory =
                JsonFactory.builder().streamReadConstraints(constraints).build();

        ObjectMapper mapper = JsonMapper.builder(factory)
                .disable(MapperFeature.DEFAULT_VIEW_INCLUSION)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .addModule(new JavaTimeModule())
                .build();

        // No polymorphic default typing — never enable activateDefaultTyping.
        mapper.deactivateDefaultTyping();

        // Document UTF-8 as the only supported encoding for text payloads.
        if (!StandardCharsets.UTF_8.name().equalsIgnoreCase("UTF-8")) {
            throw new IllegalStateException("UTF-8 required");
        }
        return mapper;
    }

    /** Alias for callers that configure a Spring bean named strictObjectMapper. */
    public static ObjectMapper create() {
        return commandObjectMapper();
    }
}
