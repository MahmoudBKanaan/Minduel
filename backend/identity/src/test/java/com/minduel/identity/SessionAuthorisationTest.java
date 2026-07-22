package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.DeleteSessionCommand;
import com.minduel.identity.application.ListSessionsQuery;
import com.minduel.identity.application.ListSessionsResult;
import com.minduel.identity.application.ListSessionsUseCase;
import com.minduel.identity.application.ObjectForbiddenException;
import com.minduel.identity.application.TerminateSessionUseCase;
import com.minduel.identity.application.port.PresenceInvalidationPort;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Authorisation boundary: one account must not list or terminate another account's sessions (KB
 * identity session UI / object ownership).
 */
class SessionAuthorisationTest {

    private static final Instant NOW = Instant.parse("2026-07-21T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemorySessions sessions;
    private InMemoryDevices devices;
    private ListSessionsUseCase listSessions;
    private TerminateSessionUseCase terminateSession;
    private AtomicInteger presenceCalls;

    private UUID accountA;
    private UUID accountB;
    private UUID sessionA1;
    private UUID sessionA2;
    private UUID sessionB1;

    @BeforeEach
    void setUp() {
        sessions = new InMemorySessions();
        devices = new InMemoryDevices();
        presenceCalls = new AtomicInteger();
        accountA = UUID.randomUUID();
        accountB = UUID.randomUUID();
        sessionA1 = UUID.randomUUID();
        sessionA2 = UUID.randomUUID();
        sessionB1 = UUID.randomUUID();

        UUID deviceA1 = UUID.randomUUID();
        UUID deviceA2 = UUID.randomUUID();
        UUID deviceB1 = UUID.randomUUID();
        devices.register(device(deviceA1, accountA, "A-Phone"));
        devices.register(device(deviceA2, accountA, "A-Tablet"));
        devices.register(device(deviceB1, accountB, "B-Phone"));

        sessions.issue(Session.issue(
                sessionA1,
                accountA,
                deviceA1,
                UUID.randomUUID(),
                new byte[] {1},
                NOW.minusSeconds(100),
                NOW.plusSeconds(3600)));
        sessions.issue(Session.issue(
                sessionA2,
                accountA,
                deviceA2,
                UUID.randomUUID(),
                new byte[] {2},
                NOW.minusSeconds(50),
                NOW.plusSeconds(3600)));
        sessions.issue(Session.issue(
                sessionB1,
                accountB,
                deviceB1,
                UUID.randomUUID(),
                new byte[] {3},
                NOW.minusSeconds(40),
                NOW.plusSeconds(3600)));

        listSessions = new ListSessionsUseCase(sessions, devices, CLOCK, actor -> Optional.of(sessionA1));
        PresenceInvalidationPort presence = (a, s) -> presenceCalls.incrementAndGet();
        terminateSession = new TerminateSessionUseCase(sessions, presence, CLOCK, (actor, now, window) -> true);
    }

    @Test
    void accountCannotListAnotherAccountsSessions() {
        ListSessionsResult forA = listSessions.list(new ListSessionsQuery(), actor(accountA));
        assertEquals(2, forA.sessions().size());
        assertTrue(forA.sessions().stream()
                .allMatch(s -> s.sessionId().equals(sessionA1) || s.sessionId().equals(sessionA2)));
        assertTrue(forA.sessions().stream().noneMatch(s -> s.sessionId().equals(sessionB1)));

        ListSessionsUseCase listAsB =
                new ListSessionsUseCase(sessions, devices, CLOCK, actor -> Optional.of(sessionB1));
        ListSessionsResult forB = listAsB.list(new ListSessionsQuery(), actor(accountB));
        assertEquals(1, forB.sessions().size());
        assertEquals(sessionB1, forB.sessions().getFirst().sessionId());
        assertTrue(forB.sessions().stream()
                .noneMatch(s -> s.sessionId().equals(sessionA1) || s.sessionId().equals(sessionA2)));
    }

    @Test
    void accountCannotTerminateAnotherAccountsSession() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> terminateSession.terminate(
                        new DeleteSessionCommand(sessionB1, "idempotency-key-authz-01"), actor(accountA)));

        assertFalse(sessions.byId.get(sessionB1).isRevoked());
        assertEquals(0, presenceCalls.get());

        // Victim's session remains listable by owner after failed cross-account terminate.
        ListSessionsUseCase listAsB =
                new ListSessionsUseCase(sessions, devices, CLOCK, actor -> Optional.of(sessionB1));
        assertEquals(
                1,
                listAsB.list(new ListSessionsQuery(), actor(accountB))
                        .sessions()
                        .size());
    }

    @Test
    void ownerCanStillTerminateOwnOtherDeviceSession() {
        assertTrue(terminateSession
                .terminate(new DeleteSessionCommand(sessionA2, "idempotency-key-authz-02"), actor(accountA))
                .terminated());
        assertTrue(sessions.byId.get(sessionA2).isRevoked());
        assertTrue(presenceCalls.get() >= 1);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "203.0.113.10");
    }

    private static Device device(UUID id, UUID accountId, String name) {
        return new Device(id, accountId, name, "ANDROID", "1.0", "NORMAL", NOW, NOW, Optional.empty());
    }

    static final class InMemorySessions implements SessionRepository {
        final Map<UUID, Session> byId = new ConcurrentHashMap<>();

        @Override
        public Session issue(Session session) {
            byId.put(session.id(), session);
            return session;
        }

        @Override
        public Optional<Session> findById(UUID sessionId) {
            return Optional.ofNullable(byId.get(sessionId));
        }

        @Override
        public Optional<Session> findByRefreshTokenHash(byte[] refreshTokenHash) {
            return Optional.empty();
        }

        @Override
        public Optional<Session> findByPreviousRefreshHash(byte[] previousRefreshHash) {
            return Optional.empty();
        }

        @Override
        public Optional<Session> findByFamilyAndRefreshHash(UUID tokenFamilyId, byte[] refreshTokenHash) {
            return Optional.empty();
        }

        @Override
        public List<Session> findActiveByAccount(UUID accountId, Instant activeAfter) {
            return byId.values().stream()
                    .filter(s -> s.accountId().equals(accountId) && s.isActive(activeAfter))
                    .toList();
        }

        @Override
        public List<Session> findByTokenFamilyId(UUID tokenFamilyId) {
            return List.of();
        }

        @Override
        public boolean rotate(
                UUID sessionId,
                byte[] expectedRefreshHash,
                byte[] nextRefreshHash,
                Instant rotatedAt,
                Instant nextExpiry) {
            return false;
        }

        @Override
        public boolean revoke(UUID sessionId, Instant revokedAt) {
            Session s = byId.get(sessionId);
            if (s == null) {
                return false;
            }
            byId.put(sessionId, s.revoke(revokedAt));
            return true;
        }

        @Override
        public int revokeFamily(UUID tokenFamilyId, Instant revokedAt) {
            return 0;
        }

        @Override
        public int revokeAllForAccount(UUID accountId, Instant revokedAt) {
            int n = 0;
            for (Session s : byId.values()) {
                if (s.accountId().equals(accountId) && !s.isRevoked()) {
                    byId.put(s.id(), s.revoke(revokedAt));
                    n++;
                }
            }
            return n;
        }

        @Override
        public boolean markReuseDetected(UUID sessionId, Instant detectedAt) {
            return false;
        }
    }

    static final class InMemoryDevices implements DeviceRepository {
        final Map<String, Device> byKey = new ConcurrentHashMap<>();

        @Override
        public Device register(Device device) {
            byKey.put(device.accountId() + ":" + device.id(), device);
            return device;
        }

        @Override
        public Optional<Device> findOwnedDevice(UUID accountId, UUID deviceId) {
            return Optional.ofNullable(byKey.get(accountId + ":" + deviceId));
        }

        @Override
        public List<Device> findActiveByAccountId(UUID accountId) {
            return byKey.values().stream()
                    .filter(d -> d.accountId().equals(accountId))
                    .toList();
        }

        @Override
        public boolean recordSeen(UUID accountId, UUID deviceId, Instant seenAt, String appVersion) {
            return true;
        }

        @Override
        public boolean revoke(UUID accountId, UUID deviceId, Instant revokedAt) {
            return true;
        }
    }
}
