package com.minduel.identity.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ListSessionsUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-07-19T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemorySessions sessions;
    private InMemoryDevices devices;
    private ListSessionsUseCase useCase;
    private UUID accountId;
    private UUID currentSessionId;
    private UUID otherSessionId;

    @BeforeEach
    void setUp() {
        sessions = new InMemorySessions();
        devices = new InMemoryDevices();
        accountId = UUID.randomUUID();
        currentSessionId = UUID.randomUUID();
        otherSessionId = UUID.randomUUID();
        UUID deviceA = UUID.randomUUID();
        UUID deviceB = UUID.randomUUID();
        devices.register(new Device(
                deviceA, accountId, "Pixel 8", "ANDROID", "1.0", "NORMAL", NOW.minusSeconds(100), NOW, Optional.empty()));
        devices.register(new Device(
                deviceB,
                accountId,
                "iPad",
                "IOS",
                "1.0",
                "ELEVATED",
                NOW.minusSeconds(50),
                NOW.minusSeconds(5),
                Optional.empty()));
        sessions.issue(Session.issue(
                currentSessionId,
                accountId,
                deviceA,
                UUID.randomUUID(),
                new byte[] {1},
                NOW.minusSeconds(90),
                NOW.plusSeconds(1000)));
        sessions.issue(Session.issue(
                otherSessionId,
                accountId,
                deviceB,
                UUID.randomUUID(),
                new byte[] {2},
                NOW.minusSeconds(40),
                NOW.plusSeconds(1000)));
        // Foreign account session must never appear
        sessions.issue(Session.issue(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new byte[] {3},
                NOW,
                NOW.plusSeconds(100)));

        useCase = new ListSessionsUseCase(
                sessions, devices, CLOCK, actor -> Optional.of(currentSessionId));
    }

    @Test
    void returnsOnlyOwnedMinimisedSessions() {
        ListSessionsResult result = useCase.list(
                new ListSessionsQuery(),
                new ActorContext(UUID.randomUUID(), Optional.of(accountId), "ip"));
        assertEquals(2, result.sessions().size());
        assertTrue(result.sessions().stream().anyMatch(ListSessionsResult.Session::current));
        assertTrue(result.sessions().stream()
                .anyMatch(s -> s.sessionId().equals(otherSessionId) && !s.current()));
        assertTrue(result.sessions().stream().noneMatch(s -> s.deviceName().contains("token")));
        assertEquals(
                ListSessionsResult.RiskState.ELEVATED,
                result.sessions().stream()
                        .filter(s -> s.sessionId().equals(otherSessionId))
                        .findFirst()
                        .orElseThrow()
                        .riskState());
    }

    @Test
    void requiresAuthenticatedAccount() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.list(
                        new ListSessionsQuery(),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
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
            return false;
        }

        @Override
        public int revokeFamily(UUID tokenFamilyId, Instant revokedAt) {
            return 0;
        }

        @Override
        public int revokeAllForAccount(UUID accountId, Instant revokedAt) {
            return 0;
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
            return byKey.values().stream().filter(d -> d.accountId().equals(accountId)).toList();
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
