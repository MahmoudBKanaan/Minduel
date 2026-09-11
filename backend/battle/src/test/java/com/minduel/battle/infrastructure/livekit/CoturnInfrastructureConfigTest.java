package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1363 coturn infrastructure config")
final class CoturnInfrastructureConfigTest {

    @Test
    void coturnUsesLongTermCredentialsRestrictedPortsAndNoAnonymous() throws Exception {
        String conf = readConfig("infrastructure/coturn/turnserver.local.conf");
        assertTrue(conf.contains("listening-port=3478"));
        assertTrue(conf.contains("tls-listening-port=5349"));
        assertTrue(conf.contains("lt-cred-mech"));
        String compose = readConfig("infrastructure/compose/compose.yaml");
        assertTrue(compose.contains("--user=${TURN_USERNAME:?Generate .env.local from .env.local.example}:"
                + "${TURN_PASSWORD:?Generate .env.local from .env.local.example}"));
        assertTrue(conf.contains("min-port=49160"));
        assertTrue(conf.contains("max-port=49200"));
        assertTrue(conf.contains("user-quota="));
        assertTrue(conf.contains("total-quota="));
        assertTrue(conf.contains("stale-nonce=300"));
        assertFalse(conf.lines().anyMatch(line -> line.trim().equals("no-auth")));
        assertTrue(conf.toLowerCase().contains("no unauthenticated")
                || conf.contains("Reject anonymous")
                || !conf.contains("no-auth"));
    }

    private static String readConfig(String relative) throws Exception {
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 10 && current != null; i++) {
            Path candidate = current.resolve(relative);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
            Path minduel = current.resolve("minduel").resolve(relative);
            if (Files.isRegularFile(minduel)) {
                return Files.readString(minduel, StandardCharsets.UTF_8);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("config not found: " + relative);
    }
}
