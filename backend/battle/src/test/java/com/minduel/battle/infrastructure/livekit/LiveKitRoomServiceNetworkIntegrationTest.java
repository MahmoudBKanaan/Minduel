package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantPort;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
final class LiveKitRoomServiceNetworkIntegrationTest {
    private static final String API_KEY = "network-test-key";
    private static final String API_SECRET = "network-test-secret-at-least-32-characters";

    @Container
    private static final GenericContainer<?> liveKit = new GenericContainer<>(
                    DockerImageName.parse(
                            "livekit/livekit-server:v1.13.5@sha256:3497163e15c48fef6e7830c78716f9e9d5edc28abf7aa90b61c86e93bbc306b1"))
            .withEnv("LIVEKIT_KEYS", API_KEY + ": " + API_SECRET)
            .withCommand("--bind", "0.0.0.0")
            .withExposedPorts(7880)
            .waitingFor(Wait.forListeningPort());

    @Test
    void createsListsRemovesAndDeletesAgainstSelfHostedServer() {
        LiveKitCredentials credentials = new LiveKitCredentials(
                API_KEY,
                API_SECRET,
                URI.create("http://" + liveKit.getHost() + ':' + liveKit.getMappedPort(7880)),
                URI.create("ws://" + liveKit.getHost() + ':' + liveKit.getMappedPort(7880)),
                List.of(new MediaGrantPort.IceServer(
                        List.of(URI.create("turn:127.0.0.1:3478")), "turn-user", "turn-password")));
        OfficialLiveKitRoomServiceGateway gateway = new OfficialLiveKitRoomServiceGateway();
        UUID battleId = UUID.randomUUID();
        String roomName = "mr_" + UUID.randomUUID().toString().replace("-", "");

        gateway.createRoom(credentials, roomName, battleId, 60, 20, 2);
        assertTrue(gateway.listRooms(credentials).stream()
                .anyMatch(room -> room.name().equals(roomName)));

        gateway.removeParticipant(
                credentials, roomName, "mp_" + UUID.randomUUID().toString().replace("-", ""));
        gateway.deleteRoom(credentials, roomName);

        assertFalse(gateway.listRooms(credentials).stream()
                .anyMatch(room -> room.name().equals(roomName)));
    }
}
