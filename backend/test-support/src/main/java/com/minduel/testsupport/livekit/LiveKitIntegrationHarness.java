package com.minduel.testsupport.livekit;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * LiveKit integration harness launching a pinned server image and two test participants (ticket
 * 2171 / KB D-034, §24, §31.3).
 *
 * <p>Participants are protocol-level test doubles representing Android clients (identity, room join
 * grant, seat). They do not require an Android device or emulator. Image pin aligns with {@code
 * minduel/config/versions.yaml} ({@code livekit_server: 1.13.5}).
 *
 * <p>Containers are not started by constructors — callers start explicitly or use Testcontainers
 * JUnit lifecycle. Dev keys are test-only and must never match production.
 */
public final class LiveKitIntegrationHarness {
    /** Pinned LiveKit server (versions.yaml livekit_server 1.13.5). */
    public static final DockerImageName LIVEKIT_SERVER = DockerImageName.parse("livekit/livekit-server:v1.13.5");

    public static final String DEV_API_KEY = "devkey";
    public static final String DEV_API_SECRET = "test-only-livekit-secret-not-production";
    public static final int HTTP_PORT = 7880;
    public static final int RTC_TCP_PORT = 7881;
    public static final int RTC_UDP_PORT = 7882;

    private LiveKitIntegrationHarness() {}

    /** New LiveKit server container (not started). */
    @SuppressWarnings("resource")
    public static GenericContainer<?> server() {
        return new GenericContainer<>(LIVEKIT_SERVER)
                .withExposedPorts(HTTP_PORT, RTC_TCP_PORT, RTC_UDP_PORT)
                .withEnv("LIVEKIT_KEYS", DEV_API_KEY + ": " + DEV_API_SECRET)
                .withCommand("--dev", "--bind", "0.0.0.0", "--port", String.valueOf(HTTP_PORT))
                .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofMinutes(2)))
                .withStartupTimeout(Duration.ofMinutes(3));
    }

    public static String wsUrl(GenericContainer<?> server) {
        Objects.requireNonNull(server, "server");
        return "ws://" + server.getHost() + ":" + server.getMappedPort(HTTP_PORT);
    }

    public static String httpUrl(GenericContainer<?> server) {
        Objects.requireNonNull(server, "server");
        return "http://" + server.getHost() + ":" + server.getMappedPort(HTTP_PORT);
    }

    /**
     * Session for one battle room with two Android/test participants (A and B).
     *
     * @param battleId stable battle UUID
     * @param roomName LiveKit room name (typically battle-scoped)
     */
    public static TwoParticipantSession session(UUID battleId, String roomName) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(roomName, "roomName");
        LiveKitTestParticipant a = LiveKitTestParticipant.androidStyle("A", battleId, roomName, "seat-a");
        LiveKitTestParticipant b = LiveKitTestParticipant.androidStyle("B", battleId, roomName, "seat-b");
        return new TwoParticipantSession(battleId, roomName, a, b, List.of(a, b));
    }

    /**
     * Wire a started server into a two-participant session (updates endpoint URLs on participants).
     */
    public static TwoParticipantSession bind(GenericContainer<?> server, TwoParticipantSession session) {
        Objects.requireNonNull(server, "server");
        Objects.requireNonNull(session, "session");
        String url = wsUrl(server);
        session.participantA().bindServerUrl(url);
        session.participantB().bindServerUrl(url);
        return session;
    }

    public record TwoParticipantSession(
            UUID battleId,
            String roomName,
            LiveKitTestParticipant participantA,
            LiveKitTestParticipant participantB,
            List<LiveKitTestParticipant> participants) {
        public TwoParticipantSession {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(roomName, "roomName");
            Objects.requireNonNull(participantA, "participantA");
            Objects.requireNonNull(participantB, "participantB");
            participants = List.copyOf(Objects.requireNonNull(participants, "participants"));
            if (participants.size() != 2) {
                throw new IllegalArgumentException("exactly two participants required");
            }
        }
    }
}
