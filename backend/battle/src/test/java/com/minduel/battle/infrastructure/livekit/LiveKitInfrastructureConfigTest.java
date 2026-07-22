package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1362 LiveKit Server 1.12.0 infrastructure config")
final class LiveKitInfrastructureConfigTest {

    @Test
    void localLiveKitConfigEnforcesTwoParticipantsAudioOnlyNoEgress() throws Exception {
        String yaml = readConfig("infrastructure/livekit/livekit.local.yaml");
        assertTrue(yaml.contains("max_participants: 2"));
        assertTrue(yaml.contains("audio/opus"));
        assertFalse(yaml.toLowerCase().contains("video/"));
        assertFalse(yaml.contains("\negress:"));
        assertFalse(yaml.toLowerCase().contains("recording"));
        assertTrue(yaml.contains("1.12.0") || yaml.contains("auto_create: false"));
        assertTrue(yaml.contains("300") || yaml.contains("TURN") || yaml.contains("turn"));
    }

    @Test
    void composePinsLiveKitServer1120() throws Exception {
        String compose = readConfig("infrastructure/compose/compose.yaml");
        assertTrue(compose.contains("livekit/livekit-server:v1.12.0"));
    }

    @Test
    void sharedComposeLiveKitYamlHasParticipantAndCodecLimits() throws Exception {
        String yaml = readConfig("infrastructure/compose/config/livekit.yaml");
        assertTrue(yaml.contains("max_participants: 2"));
        assertTrue(yaml.contains("audio/opus"));
        assertFalse(yaml.contains("\negress:"));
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
