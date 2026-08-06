package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

class HealthConfigTest {

    @Test
    void probePathsAreDocumented() {
        assertEquals("/actuator/health/liveness", HealthConfig.LIVENESS_PATH);
        assertEquals("/actuator/health/readiness", HealthConfig.READINESS_PATH);
        assertEquals("/actuator/health/startup", HealthConfig.STARTUP_PATH);
        assertTrue(HealthConfig.isKnownProbePath(HealthConfig.LIVENESS_PATH));
        assertTrue(HealthConfig.isKnownProbePath(HealthConfig.READINESS_PATH));
        assertTrue(HealthConfig.isKnownProbePath(HealthConfig.STARTUP_PATH));
        assertFalse(HealthConfig.isKnownProbePath("/actuator/env"));
        assertFalse(HealthConfig.isKnownProbePath("/actuator/beans"));
    }

    @Test
    void probeSafeHealthHasNoInternalDetails() {
        Health bare = Health.status(Status.UP).build();
        assertTrue(HealthConfig.isProbeSafe(bare));
        Health leaky = Health.status(Status.UP)
                .withDetail("db", "jdbc:postgresql://secret:5432/minduel")
                .build();
        assertFalse(HealthConfig.isProbeSafe(leaky));
        assertEquals("never", HealthConfig.SHOW_DETAILS_NEVER);
        assertEquals("health,prometheus", HealthConfig.EXPOSED_ENDPOINTS);
    }

    @Test
    void applicationYamlEnforcesMinimalHealthExposure() throws IOException {
        Path yaml = Path.of("src/main/resources/application.yaml");
        String text = Files.readString(yaml);
        assertTrue(text.contains("show-details: never"));
        assertTrue(text.contains("show-components: never"));
        assertTrue(text.contains("probes:"));
        assertTrue(text.contains("enabled: true"));
        assertTrue(text.contains("include: health,prometheus"));
        assertTrue(text.contains("liveness:"));
        assertTrue(text.contains("readiness:"));
        assertTrue(text.contains("startup:"));
        assertFalse(text.contains("include: \"*\""));
        assertFalse(text.contains("include: env"));
        assertTrue(
                text.contains(
                        "include: readinessState,postgresReadiness,redisReadiness,migrationReadiness,mailReadiness,liveKitReadiness,requiredConfiguration"));
        assertTrue(text.contains("include: livenessState"));
        assertFalse(text.contains("livenessState,redis"));
        assertFalse(text.contains("livenessState,liveKit"));
        assertFalse(text.contains("livenessState,fcm"));
    }

    @Test
    void postgresReadinessFailsClosedWithoutLeakingDetails() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(2)).thenReturn(false);
        Health health = new HealthConfig().postgresReadiness(dataSource).health();
        assertEquals(Status.DOWN, health.getStatus());
        assertTrue(health.getDetails().isEmpty());
    }

    @Test
    void requiredConfigurationReadinessFailsClosedForMissingConfiguration() {
        assertFalse(HealthConfig.requiredConfigurationPresent(null));
        Health health = new HealthConfig().requiredConfiguration(null).health();
        assertEquals(Status.DOWN, health.getStatus());
        assertTrue(health.getDetails().isEmpty());
    }
}
