package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

final class LiveKitLocalInfrastructureConfigTest {
    @Test
    void pinsImagesAndAppliesReviewedAudioOnlyRoomPolicy() throws Exception {
        String compose = read("infrastructure/compose/compose.yaml");
        assertTrue(
                compose.contains(
                        "livekit/livekit-server:v1.13.5@sha256:3497163e15c48fef6e7830c78716f9e9d5edc28abf7aa90b61c86e93bbc306b1"));
        assertTrue(compose.contains(
                "coturn/coturn:4.17.0-r0@sha256:7df59bcd84800c3978da2dd0d7fb17a8179e77a8bf667f678813120a9f18b094"));

        String config = read("infrastructure/livekit/livekit.local.yaml");
        assertTrue(config.contains("port: 7880"));
        assertTrue(config.contains("tcp_port: 7881"));
        assertTrue(config.contains("udp_port: 7882"));
        assertTrue(config.contains("auto_create: false"));
        assertTrue(config.contains("max_participants: 2"));
        assertTrue(config.contains("mime: audio/opus"));
        assertTrue(config.contains("keys: {}"));
        assertTrue(config.contains("http://backend:9000/internal/livekit/webhook"));
        assertTrue(compose.contains("--webhook.api_key"));
        assertTrue(compose.contains("MINDUEL_LIVEKIT_API_SECRET"));
        assertFalse(config.contains("video/"));
        assertFalse(config.contains("\negress:"));
        assertFalse(config.contains("\ningress:"));
        assertFalse(config.contains("transcription"));
        assertFalse(compose.contains("livekit/egress"));
        assertFalse(compose.contains("livekit/ingress"));
        assertFalse(config.contains("api-secret"));
    }

    private static String read(String relative) throws Exception {
        Path current = Path.of("").toAbsolutePath();
        for (int index = 0; index < 10 && current != null; index++) {
            Path candidate = current.resolve(relative);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("config not found: " + relative);
    }
}
