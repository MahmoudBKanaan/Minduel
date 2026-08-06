package com.minduel.config;

import java.sql.Connection;
import javax.sql.DataSource;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.context.annotation.Configuration;

/**
 * Documents and enforces safe health probe exposure for Minduel (KB ops / D-031).
 *
 * <p>Probe paths (Spring Boot Actuator with {@code management.endpoint.health.probes.enabled=true}):
 *
 * <ul>
 *   <li>{@code /actuator/health/liveness}
 *   <li>{@code /actuator/health/readiness}
 *   <li>{@code /actuator/health/startup}
 * </ul>
 *
 * <p>Only the {@code health} endpoint is exposed; {@code show-details} and {@code show-components}
 * are {@code never} so responses do not disclose dependency hosts, versions or exception text.
 * See {@code application.yaml} {@code management.*} keys.
 */
@Configuration
public class HealthConfig {
    public static final String LIVENESS_PATH = "/actuator/health/liveness";
    public static final String READINESS_PATH = "/actuator/health/readiness";
    public static final String STARTUP_PATH = "/actuator/health/startup";

    public static final String SHOW_DETAILS_NEVER = "never";
    public static final String EXPOSED_ENDPOINTS = "health";

    @org.springframework.context.annotation.Bean("postgresReadiness")
    HealthIndicator postgresReadiness(DataSource dataSource) {
        return () -> {
            try (Connection connection = dataSource.getConnection()) {
                return connection.isValid(2)
                        ? Health.up().build()
                        : Health.down().build();
            } catch (Exception unavailable) {
                return Health.down().build();
            }
        };
    }

    @org.springframework.context.annotation.Bean("requiredConfiguration")
    HealthIndicator requiredConfiguration(MinduelProperties properties) {
        return () -> requiredConfigurationPresent(properties)
                ? Health.up().build()
                : Health.down().build();
    }

    @org.springframework.context.annotation.Bean("startupState")
    HealthIndicator startupState() {
        return () -> Health.up().build();
    }

    static boolean requiredConfigurationPresent(MinduelProperties properties) {
        return properties != null
                && hasText(properties.database().host())
                && hasText(properties.database().username())
                && hasText(properties.auth().algorithmVersion())
                && hasText(properties.queue().algorithmVersion())
                && hasText(properties.battle().algorithmVersion())
                && hasText(properties.media().host())
                && !properties.media().recordingEnabled();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** True when a health payload is safe for public probes (status only, no internals). */
    public static boolean isProbeSafe(Health health) {
        if (health == null) {
            return false;
        }
        Status status = health.getStatus();
        if (status == null) {
            return false;
        }
        // UP/DOWN/OUT_OF_SERVICE/UNKNOWN are fine; details must stay empty for probe-safe payloads.
        return health.getDetails() == null || health.getDetails().isEmpty();
    }

    public static boolean isKnownProbePath(String path) {
        return LIVENESS_PATH.equals(path)
                || READINESS_PATH.equals(path)
                || STARTUP_PATH.equals(path)
                || "/actuator/health".equals(path);
    }
}
