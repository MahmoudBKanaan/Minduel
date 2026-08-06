package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class JacksonConfigTest {
    private final com.fasterxml.jackson.databind.ObjectMapper mapper = new JacksonConfig().objectMapper();

    @Test
    void rejectsUnknownAndTrailingDtoInput() {
        assertThatThrownBy(() -> mapper.readValue("{\"name\":\"ok\",\"extra\":true}", Command.class))
                .isInstanceOf(com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException.class);
        assertThatThrownBy(() -> mapper.readValue("{\"name\":\"ok\"} {}", Command.class))
                .isInstanceOf(com.fasterxml.jackson.core.JsonProcessingException.class);
    }

    @Test
    void serializesInstantsAsStableRfc3339Utc() throws Exception {
        assertThat(mapper.writeValueAsString(Instant.parse("2026-08-06T18:00:00Z")))
                .isEqualTo("\"2026-08-06T18:00:00Z\"");
    }

    record Command(String name) {}
}
