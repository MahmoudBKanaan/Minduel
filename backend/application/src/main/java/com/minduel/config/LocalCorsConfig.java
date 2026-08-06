package com.minduel.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Exact-origin browser access for the participant/admin HTTP and WebSocket handshakes. */
@Configuration
public class LocalCorsConfig implements WebMvcConfigurer {
    private static final List<String> METHODS = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    private static final List<String> HEADERS = List.of(
            "Authorization", "Content-Type", "Idempotency-Key", "X-Correlation-Id", "X-Requested-With");

    private final String[] allowedOrigins;

    public LocalCorsConfig(
            @Value("${minduel.cors.allowed-origins:https://admin.minduel.local}") String configuredOrigins) {
        this.allowedOrigins = parseAllowedOrigins(configuredOrigins).toArray(String[]::new);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        configure(registry, "/v1/**");
        configure(registry, "/admin/**");
        configure(registry, "/ws/**");
    }

    private void configure(CorsRegistry registry, String path) {
        registry.addMapping(path)
                .allowedOrigins(allowedOrigins)
                .allowedMethods(METHODS.toArray(String[]::new))
                .allowedHeaders(HEADERS.toArray(String[]::new))
                .exposedHeaders("X-Correlation-Id")
                .allowCredentials(true)
                .maxAge(600);
    }

    static List<String> parseAllowedOrigins(String configuredOrigins) {
        if (configuredOrigins == null || configuredOrigins.isBlank()) {
            throw new IllegalArgumentException("minduel.cors.allowed-origins must contain at least one exact origin");
        }
        Set<String> origins = new LinkedHashSet<>();
        Arrays.stream(configuredOrigins.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .forEach(value -> origins.add(validateOrigin(value)));
        if (origins.isEmpty()) {
            throw new IllegalArgumentException("minduel.cors.allowed-origins must contain at least one exact origin");
        }
        return List.copyOf(origins);
    }

    private static String validateOrigin(String value) {
        if (value.contains("*")) {
            throw new IllegalArgumentException("wildcard CORS origins are prohibited when credentials are enabled");
        }
        try {
            URI origin = new URI(value);
            String scheme = origin.getScheme() == null ? "" : origin.getScheme().toLowerCase(Locale.ROOT);
            if (!(scheme.equals("http") || scheme.equals("https"))
                    || origin.getHost() == null
                    || origin.getUserInfo() != null
                    || (origin.getPath() != null && !origin.getPath().isEmpty())
                    || origin.getQuery() != null
                    || origin.getFragment() != null) {
                throw new IllegalArgumentException("CORS entry is not an exact HTTP(S) origin: " + value);
            }
            return value;
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("invalid CORS origin: " + value, exception);
        }
    }
}
