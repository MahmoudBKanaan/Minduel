package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;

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
        Health leaky = Health.status(Status.UP).withDetail("db", "jdbc:postgresql://secret:5432/minduel").build();
        assertFalse(HealthConfig.isProbeSafe(leaky));
        assertEquals("never", HealthConfig.SHOW_DETAILS_NEVER);
        assertEquals("health", HealthConfig.EXPOSED_ENDPOINTS);
    }

    @Test
    void applicationYamlEnforcesMinimalHealthExposure() throws IOException {
        Path yaml = Path.of("src/main/resources/application.yaml");
        String text = Files.readString(yaml);
        assertTrue(text.contains("show-details: never"));
        assertTrue(text.contains("show-components: never"));
        assertTrue(text.contains("probes:"));
        assertTrue(text.contains("enabled: true"));
        assertTrue(text.contains("include: health"));
        assertTrue(text.contains("liveness:"));
        assertTrue(text.contains("readiness:"));
        assertTrue(text.contains("startup:"));
        assertFalse(text.contains("include: \"*\""));
        assertFalse(text.contains("include: env"));
    }
}
