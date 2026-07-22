package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.InMemoryQueuePorts.Memberships;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Presence;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Sessions;
import com.minduel.matchmaking.application.QueueHeartbeatService.HeartbeatCommand;
import com.minduel.matchmaking.application.QueueHeartbeatService.HeartbeatResult;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class QueueHeartbeatServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-19T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Sessions sessions;
    private Memberships memberships;
    private Presence presence;
    private QueueHeartbeatService service;
    private UUID accountId;
    private UUID sessionId;
    private UUID membershipId;

    @BeforeEach
    void setUp() {
        sessions = new Sessions();
        memberships = new Memberships();
        presence = new Presence();
        service = new QueueHeartbeatService(sessions, memberships, presence, CLOCK);
        accountId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
        membershipId = UUID.randomUUID();
        sessions.active.put(accountId, sessionId);
        memberships.enqueue(
                membershipId,
                accountId,
                QueuePartition.random("en", "v1", "global"),
                NOW.minusSeconds(10),
                "join-key-abcdefghij",
                sessionId);
    }

    @Test
    void requiresAuthenticatedActor() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> service.heartbeat(
                        new HeartbeatCommand(membershipId),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "x")));
    }

    @Test
    void refreshesQueueAndPresenceTtlWhenSessionAndMembershipMatch() {
        HeartbeatResult result =
                service.heartbeat(new HeartbeatCommand(membershipId), actor(accountId));
        assertTrue(result.refreshed());
        assertEquals(NOW, result.heartbeatAt());
        assertEquals(1, presence.refreshCount);
        assertEquals(
                NOW,
                memberships.findByAccount(accountId).orElseThrow().heartbeatAt());
    }

    @Test
    void rejectsWhenSessionInactive() {
        sessions.active.remove(accountId);
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.heartbeat(new HeartbeatCommand(membershipId), actor(accountId)));
        assertEquals(0, presence.refreshCount);
    }

    @Test
    void rejectsUnexpectedMembershipWithoutRefreshingPresence() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.heartbeat(new HeartbeatCommand(UUID.randomUUID()), actor(accountId)));
        assertEquals(0, presence.refreshCount);
    }

    @Test
    void rejectsWhenPresenceRefreshFails() {
        presence.refreshOk = false;
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.heartbeat(new HeartbeatCommand(membershipId), actor(accountId)));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }
}
