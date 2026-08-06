package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class LocalCorsConfigTest {
    @Test
    void acceptsAndDeduplicatesExactHttpOrigins() {
        assertEquals(
                List.of("https://admin.minduel.local", "http://localhost:4173"),
                LocalCorsConfig.parseAllowedOrigins(
                        "https://admin.minduel.local,http://localhost:4173,https://admin.minduel.local"));
    }

    @Test
    void rejectsCredentialedWildcardOrigins() {
        assertThrows(
                IllegalArgumentException.class,
                () -> LocalCorsConfig.parseAllowedOrigins("https://*.minduel.local"));
    }

    @Test
    void rejectsUrlsThatAreNotOrigins() {
        assertThrows(
                IllegalArgumentException.class,
                () -> LocalCorsConfig.parseAllowedOrigins("https://admin.minduel.local/v1"));
    }
}
