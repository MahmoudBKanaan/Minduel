package com.minduel.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Exact-origin browser access with an explicitly separate administrator origin. */
@Configuration
public class LocalCorsConfig implements WebMvcConfigurer {
    private static final List<String> METHODS = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    private static final List<String> PARTICIPANT_HEADERS =
            List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Correlation-Id", "X-Requested-With");
    private static final List<String> ADMIN_HEADERS =
            List.of("Authorization", "Content-Type", "X-Admin-Purpose", "X-Correlation-Id", "X-Requested-With");

    private final String[] participantOrigins;
    private final String adminOrigin;

    public LocalCorsConfig(RuntimeProperties.Origins origins, RuntimeProperties.Admin admin) {
        this.participantOrigins = origins.allowed().stream().map(URI::toString).toArray(String[]::new);
        this.adminOrigin = admin.origin().toString();
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        configure(registry, "/v1/**", participantOrigins, PARTICIPANT_HEADERS);
        configure(registry, "/ws/**", participantOrigins, PARTICIPANT_HEADERS);
        configure(registry, "/admin/v1/**", new String[] {adminOrigin}, ADMIN_HEADERS);
    }

    private void configure(CorsRegistry registry, String path, String[] origins, List<String> headers) {
        registry.addMapping(path)
                .allowedOrigins(origins)
                .allowedMethods(METHODS.toArray(String[]::new))
                .allowedHeaders(headers.toArray(String[]::new))
                .exposedHeaders("X-Correlation-Id")
                // Both boundaries use Authorization bearer tokens, never browser cookies.
                .allowCredentials(false)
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
