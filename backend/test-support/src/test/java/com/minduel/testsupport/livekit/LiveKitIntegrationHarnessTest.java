package com.minduel.testsupport.livekit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

/**
 * Contract tests for LiveKit harness (ticket 2171). Does not start Docker — validates pin, two
 * participants and grant lifecycle only.
 */
class LiveKitIntegrationHarnessTest {

    @Test
    void serverImageIsPinnedToVersionsBaseline() {
        assertTrue(
                LiveKitIntegrationHarness.LIVEKIT_SERVER.asCanonicalNameString().contains("1.13.5")
                        || LiveKitIntegrationHarness.LIVEKIT_SERVER
                                .asCanonicalNameString()
                                .contains("v1.13"));
        GenericContainer<?> server = LiveKitIntegrationHarness.server();
        assertNotNull(server);
        assertTrue(LiveKitIntegrationHarness.DEV_API_SECRET.toLowerCase().contains("test"));
        assertTrue(!LiveKitIntegrationHarness.DEV_API_SECRET.toLowerCase().contains("prod")
                || LiveKitIntegrationHarness.DEV_API_SECRET.contains("not-production"));
    }

    @Test
    void twoAndroidStyleParticipantsHaveDistinctIdentitiesAndSeats() {
        UUID battleId = UUID.fromString("11111111-1111-4111-8111-111111111111");
        LiveKitIntegrationHarness.TwoParticipantSession session =
                LiveKitIntegrationHarness.session(battleId, "battle-" + battleId);
        assertEquals(2, session.participants().size());
        assertNotEquals(
                session.participantA().identity(), session.participantB().identity());
        assertEquals("seat-a", session.participantA().seat());
        assertEquals("seat-b", session.participantB().seat());
        assertTrue(session.participantA().identity().startsWith("android-test-"));
        assertTrue(session.participantB().identity().startsWith("android-test-"));
    }

    @Test
    void fakeGrantsAndJoinLifecycle() {
        UUID battleId = UUID.fromString("22222222-2222-4222-8222-222222222222");
        LiveKitIntegrationHarness.TwoParticipantSession session = LiveKitIntegrationHarness.session(battleId, "room-x");
        var grantA = session.participantA().issueFakeGrant(Duration.ofMinutes(5));
        var grantB = session.participantB().issueFakeGrant(Duration.ofMinutes(5));
        assertTrue(grantA.participantToken().startsWith("lk-fake."));
        assertTrue(grantB.participantToken().startsWith("lk-fake."));
        session.participantA().markJoined();
        session.participantB().markJoined();
        assertEquals(
                LiveKitTestParticipant.JoinState.JOINED, session.participantA().state());
        assertEquals(
                LiveKitTestParticipant.JoinState.JOINED, session.participantB().state());
        session.participantA().markDisconnected();
        assertEquals(
                LiveKitTestParticipant.JoinState.DISCONNECTED,
                session.participantA().state());
    }

    @Test
    void grantTtlMustBeWithinMediaPolicy() {
        UUID battleId = UUID.randomUUID();
        LiveKitTestParticipant p = LiveKitTestParticipant.androidStyle("A", battleId, "r", "seat-a");
        assertThrows(IllegalArgumentException.class, () -> p.issueFakeGrant(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> p.issueFakeGrant(Duration.ofMinutes(30)));
    }

    @Test
    void joinWithoutGrantFails() {
        UUID battleId = UUID.randomUUID();
        LiveKitTestParticipant p = LiveKitTestParticipant.androidStyle("A", battleId, "r", "seat-a");
        assertThrows(IllegalStateException.class, p::markJoined);
    }
}
