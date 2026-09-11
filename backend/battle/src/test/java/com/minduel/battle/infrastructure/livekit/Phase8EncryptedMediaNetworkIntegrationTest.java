package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaAdmissionPolicy;
import com.minduel.battle.application.media.MediaGrantClaims;
import com.minduel.battle.application.media.MediaGrantPort.CloseRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.IceServer;
import com.minduel.battle.application.media.MediaGrantPort.IssueParticipantGrantCommand;
import com.minduel.battle.application.media.MediaGrantPort.ParticipantGrant;
import com.minduel.battle.application.media.MediaGrantPort.RevokeParticipantCommand;
import com.minduel.battle.observability.MediaOperationalMetricService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Phase 8 media-path proof using only local containers.
 *
 * <p>The backend adapter creates the room and issues both scoped grants. Two synthetic clients then
 * publish mono Opus with LiveKit GCM frame encryption, decrypt and consume the peer's PCM, exercise
 * authoritative revocation/rejoin, and observe room deletion. The relay variant forces Pion's ICE
 * transport policy to RELAY, so successful peer audio proves Coturn carried the media path.
 */
@Tag("media-container")
@Testcontainers(disabledWithoutDocker = true)
final class Phase8EncryptedMediaNetworkIntegrationTest {
    private static final String API_KEY = "phase8-key";
    private static final String API_SECRET = "phase8-secret-at-least-32-characters";
    private static final String TURN_USER = "phase8-turn";
    private static final String TURN_PASSWORD = "phase8-turn-password-32-characters";
    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final DockerImageName LIVEKIT_IMAGE = DockerImageName.parse(
            "livekit/livekit-server:v1.13.5@sha256:3497163e15c48fef6e7830c78716f9e9d5edc28abf7aa90b61c86e93bbc306b1");
    private static final DockerImageName COTURN_IMAGE = DockerImageName.parse(
            "coturn/coturn:4.17.0-r0@sha256:7df59bcd84800c3978da2dd0d7fb17a8179e77a8bf667f678813120a9f18b094");
    private static final Network NETWORK = Network.newNetwork();
    private static final Path CLIENT_ROOT = repositoryRoot().resolve("tests/media/phase8-client");
    private static final ImageFromDockerfile CLIENT_IMAGE =
            new ImageFromDockerfile("minduel/phase8-client:test", false).withFileFromPath(".", CLIENT_ROOT);

    @Container
    private static final GenericContainer<?> coturn = new GenericContainer<>(COTURN_IMAGE)
            .withNetwork(NETWORK)
            .withNetworkAliases("coturn")
            .withCopyFileToContainer(
                    MountableFile.forClasspathResource("phase8/coturn.conf"), "/etc/coturn/turnserver.conf")
            .withCommand("-c", "/etc/coturn/turnserver.conf")
            .withExposedPorts(3478, 9641)
            .waitingFor(Wait.forLogMessage(".*prometheus collector started successfully.*\n", 1)
                    .withStartupTimeout(TIMEOUT));

    @Container
    private static final GenericContainer<?> liveKit = new GenericContainer<>(LIVEKIT_IMAGE)
            .dependsOn(coturn)
            .withNetwork(NETWORK)
            .withNetworkAliases("livekit")
            .withCopyFileToContainer(
                    MountableFile.forClasspathResource("phase8/livekit.yaml"), "/etc/livekit/livekit.yaml")
            .withCommand("--config", "/etc/livekit/livekit.yaml", "--bind", "0.0.0.0")
            .withExposedPorts(7880, 6789)
            .waitingFor(Wait.forListeningPort().withStartupTimeout(TIMEOUT));

    @BeforeAll
    static void buildSyntheticClientBeforeIssuingShortLivedGrants() throws Exception {
        CLIENT_IMAGE.get();
    }

    @Test
    void exchangesEncryptedAudioReconnectsRevokesAndCleansUp() {
        exerciseMediaPath(false);
    }

    @Test
    void exchangesEncryptedAudioWhenDirectCandidatesAreForbidden() {
        exerciseMediaPath(true);
    }

    @Test
    void bothParticipantsHearRemoteAudioAndMuteStopsFramesWithoutVideoOrRecording() {
        UUID battleId = UUID.randomUUID();
        String roomName = "mr_" + compactId();
        String e2eeSecret = "phase8-e2ee-" + compactId();
        LiveKitCredentials credentials = credentials();
        OfficialLiveKitRoomServiceGateway gateway = new OfficialLiveKitRoomServiceGateway();
        LiveKitMediaGrantAdapter adapter = new LiveKitMediaGrantAdapter(
                () -> credentials,
                Clock.systemUTC(),
                new ObjectMapper(),
                new MediaAdmissionPolicy(true, 4, 2, Duration.ofMinutes(30)),
                gateway,
                new MediaOperationalMetricService(new SimpleMeterRegistry()));
        List<GenericContainer<?>> clients = new ArrayList<>();
        try {
            createRoomWhenReady(adapter, gateway, battleId, roomName);
            GenericContainer<?> clientA =
                    startClient(issue(adapter, battleId, roomName, "mp_" + compactId(), "A"), e2eeSecret, false, 0);
            clients.add(clientA);
            GenericContainer<?> clientB =
                    startClient(issue(adapter, battleId, roomName, "mp_" + compactId(), "B"), e2eeSecret, false, 2_000);
            clients.add(clientB);
            await("both clients receive decrypted remote PCM", () -> hasAudio(clientA) && hasAudio(clientB));
            await("client B applies microphone mute", () -> clientB.getLogs().contains("MICROPHONE_MUTED_IMMEDIATELY"));
            try {
                Thread.sleep(1_000);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }
            int samplesAfterJitterDrain = maximumReceivedSamples(clientA.getLogs());
            try {
                Thread.sleep(2_000);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }
            assertTrue(samplesAfterJitterDrain >= 20, "peer PCM was received before mute");
            assertTrue(
                    maximumReceivedSamples(clientA.getLogs()) <= samplesAfterJitterDrain + 20,
                    "remote frames continued after publication mute");
            assertTrue(clientA.getLogs().contains("E2EE_AUDIO_PUBLISHED codec=opus channels=1"));
            assertTrue(clientB.getLogs().contains("E2EE_AUDIO_PUBLISHED codec=opus channels=1"));
            assertFalse(clientA.getLogs().toLowerCase().contains("video"));
            assertFalse(clientB.getLogs().toLowerCase().contains("video"));
        } finally {
            clients.forEach(container -> {
                try {
                    container.stop();
                } catch (RuntimeException ignored) {
                    // Testcontainers/Ryuk provides final cleanup.
                }
            });
            if (adapter.hasRoom(battleId)) adapter.closeRoom(new CloseRoomCommand(battleId, roomName));
        }
    }

    private void exerciseMediaPath(boolean forceRelay) {
        UUID battleId = UUID.randomUUID();
        String roomName = "mr_" + compactId();
        String identityA = "mp_" + compactId();
        String identityB = "mp_" + compactId();
        String e2eeSecret = "phase8-e2ee-" + compactId();
        LiveKitCredentials credentials = credentials();
        OfficialLiveKitRoomServiceGateway gateway = new OfficialLiveKitRoomServiceGateway();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        LiveKitMediaGrantAdapter adapter = new LiveKitMediaGrantAdapter(
                () -> credentials,
                Clock.systemUTC(),
                new ObjectMapper(),
                new MediaAdmissionPolicy(true, 4, 2, Duration.ofMinutes(30)),
                gateway,
                new MediaOperationalMetricService(registry));
        List<GenericContainer<?>> clients = new ArrayList<>();

        try {
            createRoomWhenReady(adapter, gateway, battleId, roomName);
            ParticipantGrant grantA = issue(adapter, battleId, roomName, identityA, "A");
            ParticipantGrant grantB = issue(adapter, battleId, roomName, identityB, "B");

            GenericContainer<?> clientA = startClient(grantA, e2eeSecret, forceRelay, 0);
            clients.add(clientA);
            GenericContainer<?> clientB = startClient(grantB, e2eeSecret, forceRelay, 0);
            clients.add(clientB);
            await("both clients receive decrypted audio", () -> hasAudio(clientA) && hasAudio(clientB));

            adapter.revokeParticipant(new RevokeParticipantCommand(battleId, roomName, identityB));
            await("revoked participant disconnects", () -> clientB.getLogs().contains("CLIENT_REVOKED"));

            IssueParticipantGrantCommand reconnect = grantCommand(battleId, roomName, identityB, "B");
            adapter.authorizeParticipant(reconnect);
            ParticipantGrant reconnectGrant = adapter.issueParticipantGrant(reconnect);
            GenericContainer<?> reconnectedB = startClient(reconnectGrant, e2eeSecret, forceRelay, 0);
            clients.add(reconnectedB);
            await("reconnected client receives encrypted audio", () -> hasAudio(reconnectedB));
            await("peer observes the reconnected encrypted track", () -> clientA.getLogs()
                    .contains("E2EE_TRACK_SUBSCRIBED count=2"));

            adapter.closeRoom(new CloseRoomCommand(battleId, roomName));
            await(
                    "room deletion disconnects remaining clients",
                    () -> clientA.getLogs().contains("CLIENT_REVOKED")
                            && reconnectedB.getLogs().contains("CLIENT_REVOKED"));
            assertFalse(gateway.listRooms(credentials).stream()
                    .anyMatch(room -> room.name().equals(roomName)));
            assertTrue(registry.get(MediaOperationalMetricService.ROOM_CREATION)
                            .tag("outcome", "success")
                            .counter()
                            .count()
                    >= 1.0);
            assertTrue(registry.get(MediaOperationalMetricService.ROOM_CLEANUP)
                            .tag("outcome", "success")
                            .counter()
                            .count()
                    >= 1.0);
            if (forceRelay) {
                assertTrue(clientA.getLogs().contains("CLIENT_CONNECTED ice_policy=relay"));
                assertTrue(clientB.getLogs().contains("CLIENT_CONNECTED ice_policy=relay"));
            }
        } finally {
            clients.forEach(container -> {
                try {
                    container.stop();
                } catch (RuntimeException ignored) {
                    // Best-effort cleanup; Testcontainers will also reap these containers.
                }
            });
            if (adapter.hasRoom(battleId)) {
                adapter.closeRoom(new CloseRoomCommand(battleId, roomName));
            }
        }
    }

    private static void createRoomWhenReady(
            LiveKitMediaGrantAdapter adapter,
            OfficialLiveKitRoomServiceGateway gateway,
            UUID battleId,
            String roomName) {
        awaitControlPlane(gateway);
        Instant deadline = Instant.now().plus(TIMEOUT);
        IllegalStateException last = null;
        while (Instant.now().isBefore(deadline)) {
            try {
                adapter.createRoom(new CreateRoomCommand(battleId, roomName));
                return;
            } catch (IllegalStateException exception) {
                last = exception;
                try {
                    Thread.sleep(500);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw exception;
                }
            }
        }
        throw last != null ? last : new IllegalStateException("LiveKit create-room did not succeed");
    }

    private static void awaitControlPlane(OfficialLiveKitRoomServiceGateway gateway) {
        Instant deadline = Instant.now().plus(TIMEOUT);
        IllegalStateException last = null;
        while (Instant.now().isBefore(deadline)) {
            try {
                gateway.listRooms(credentials());
                return;
            } catch (IllegalStateException exception) {
                last = exception;
                try {
                    Thread.sleep(250);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("interrupted while waiting for LiveKit control plane", interrupted);
                }
            }
        }
        throw new IllegalStateException("LiveKit control plane is not ready", last);
    }

    private static ParticipantGrant issue(
            LiveKitMediaGrantAdapter adapter, UUID battleId, String roomName, String identity, String seat) {
        IssueParticipantGrantCommand command = grantCommand(battleId, roomName, identity, seat);
        adapter.authorizeParticipant(command);
        return adapter.issueParticipantGrant(command);
    }

    private static IssueParticipantGrantCommand grantCommand(
            UUID battleId, String roomName, String identity, String seat) {
        Duration ttl = Duration.ofMinutes(5);
        return new IssueParticipantGrantCommand(
                battleId,
                roomName,
                identity,
                seat,
                ttl,
                MediaGrantClaims.battleAudioOnly(
                        identity, seat, roomName, Instant.now().plus(ttl)));
    }

    private static GenericContainer<?> startClient(
            ParticipantGrant grant, String e2eeSecret, boolean forceRelay, long muteAfterMillis) {
        GenericContainer<?> client = new GenericContainer<>(CLIENT_IMAGE)
                .withNetwork(NETWORK)
                .withEnv("LIVEKIT_URL", grant.serverUrl().toString())
                .withEnv("LIVEKIT_TOKEN", grant.participantToken())
                .withEnv("E2EE_SHARED_SECRET", e2eeSecret)
                .withEnv("FORCE_RELAY", Boolean.toString(forceRelay))
                .waitingFor(Wait.forLogMessage(".*CLIENT_CONNECTED.*\n", 1).withStartupTimeout(TIMEOUT));
        if (muteAfterMillis > 0) client.withEnv("MUTE_AFTER_MILLIS", Long.toString(muteAfterMillis));
        client.start();
        return client;
    }

    private static int maximumReceivedSamples(String logs) {
        return logs.lines()
                .filter(line -> line.contains("E2EE_AUDIO_RECEIVED samples="))
                .mapToInt(line -> Integer.parseInt(
                        line.substring(line.lastIndexOf('=') + 1).trim()))
                .max()
                .orElse(0);
    }

    private static LiveKitCredentials credentials() {
        return new LiveKitCredentials(
                API_KEY,
                API_SECRET,
                URI.create("http://" + liveKit.getHost() + ':' + liveKit.getMappedPort(7880)),
                URI.create("ws://livekit:7880"),
                List.of(new IceServer(List.of(URI.create("turn:coturn:3478")), TURN_USER, TURN_PASSWORD)));
    }

    private static boolean hasAudio(GenericContainer<?> client) {
        return client.getLogs().contains("E2EE_AUDIO_RECEIVED samples=20");
    }

    private static void await(String description, BooleanSupplier condition) {
        Instant deadline = Instant.now().plus(TIMEOUT);
        while (Instant.now().isBefore(deadline)) {
            if (condition.getAsBoolean()) {
                return;
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("interrupted while waiting for " + description, exception);
            }
        }
        throw new AssertionError("timed out waiting for " + description);
    }

    private static String compactId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static Path repositoryRoot() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            if (Files.isDirectory(current.resolve("tests/media/phase8-client"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException(
                "cannot locate repository root from " + Path.of("").toAbsolutePath());
    }
}
