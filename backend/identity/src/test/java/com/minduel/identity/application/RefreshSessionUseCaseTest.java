package com.minduel.identity.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RefreshSessionUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-07-19T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemorySessions sessions;
    private InMemoryDevices devices;
    private RefreshSessionUseCase useCase;
    private UUID accountId;
    private UUID deviceId;
    private UUID sessionId;
    private byte[] currentHash;

    @BeforeEach
    void setUp() {
        sessions = new InMemorySessions();
        devices = new InMemoryDevices();
        accountId = UUID.randomUUID();
        deviceId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
        currentHash = sha("refresh-1");
        devices.register(
                new Device(deviceId, accountId, "Phone", "ANDROID", "1.0.0", "NORMAL", NOW, NOW, Optional.empty()));
        sessions.issue(Session.issue(
                sessionId,
                accountId,
                deviceId,
                UUID.randomUUID(),
                currentHash,
                NOW.minusSeconds(60),
                NOW.plusSeconds(3600)));

        AtomicInteger issueCount = new AtomicInteger();
        IdentityCryptoPort crypto = new IdentityCryptoPort() {
            @Override
            public byte[] emailLookupHash(String e) {
                return sha(e);
            }

            @Override
            public byte[] encryptEmail(String e) {
                return e.getBytes(StandardCharsets.UTF_8);
            }

            @Override
            public byte[] hashToken(String rawToken) {
                return sha(rawToken);
            }

            @Override
            public String generateOpaqueToken() {
                return "t";
            }
        };
        useCase = new RefreshSessionUseCase(
                sessions,
                devices,
                crypto,
                (a, s, n) -> {
                    int i = issueCount.incrementAndGet();
                    return new SessionCredentialIssuer.IssuedCredentials(
                            "access-" + i, n.plusSeconds(900), "refresh-" + (i + 1), sha("refresh-" + (i + 1)));
                },
                CLOCK);
    }

    @Test
    void rotatesRefreshTokenAndStoresPreviousHash() {
        RefreshSessionResult result = useCase.refresh(
                new RefreshSessionCommand("refresh-1", deviceId, "idempotency-key-40"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "ip"));

        assertEquals(sessionId, result.sessionId());
        assertTrue(result.accessToken().startsWith("access-"));
        assertTrue(result.refreshToken().startsWith("refresh-"));
        Session stored = sessions.byId.get(sessionId);
        assertTrue(stored.previousHash().isPresent());
        assertTrue(Arrays.equals(currentHash, stored.previousHash().orElseThrow()));
        assertTrue(Arrays.equals(sha("refresh-2"), stored.refreshTokenHash()));
    }

    @Test
    void rejectsWrongDeviceAndRevokesFamilyOnReuse() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.refresh(
                        new RefreshSessionCommand("refresh-1", UUID.randomUUID(), "idempotency-key-41"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));

        // First rotation
        useCase.refresh(
                new RefreshSessionCommand("refresh-1", deviceId, "idempotency-key-42"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "ip"));
        // Reuse old token
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.refresh(
                        new RefreshSessionCommand("refresh-1", deviceId, "idempotency-key-43"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
        assertTrue(sessions.byId.get(sessionId).isReuseDetected() || sessions.familyRevoked);
    }

    @Test
    void productionSessionTtlIsThirtyDaysAndRotationIsMandatory() {
        assertEquals(Duration.ofDays(30), RefreshSessionUseCase.DEFAULT_SESSION_TTL);
        assertTrue(RefreshSessionUseCase.ROTATE_ON_EVERY_REFRESH);
        IdentityCryptoPort crypto = new IdentityCryptoPort() {
            @Override
            public byte[] emailLookupHash(String e) {
                return sha(e);
            }

            @Override
            public byte[] encryptEmail(String e) {
                return e.getBytes(StandardCharsets.UTF_8);
            }

            @Override
            public byte[] hashToken(String rawToken) {
                return sha(rawToken);
            }

            @Override
            public String generateOpaqueToken() {
                return "t";
            }
        };
        assertThrows(
                IllegalArgumentException.class,
                () -> new RefreshSessionUseCase(
                        sessions,
                        devices,
                        crypto,
                        (a, s, n) ->
                                new SessionCredentialIssuer.IssuedCredentials("a", n.plusSeconds(60), "r", sha("r")),
                        CLOCK,
                        Duration.ofDays(31)));
    }

    private static byte[] sha(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    static final class InMemorySessions implements SessionRepository {
        final Map<UUID, Session> byId = new ConcurrentHashMap<>();
        boolean familyRevoked;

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
            return byId.values().stream()
                    .filter(s -> Arrays.equals(s.refreshTokenHash(), refreshTokenHash))
                    .findFirst();
        }

        @Override
        public Optional<Session> findByPreviousRefreshHash(byte[] previousRefreshHash) {
            return byId.values().stream()
                    .filter(s -> s.previousHash()
                            .map(p -> Arrays.equals(p, previousRefreshHash))
                            .orElse(false))
                    .findFirst();
        }

        @Override
        public Optional<Session> findByFamilyAndRefreshHash(UUID tokenFamilyId, byte[] refreshTokenHash) {
            return findByRefreshTokenHash(refreshTokenHash)
                    .filter(s -> s.tokenFamilyId().equals(tokenFamilyId));
        }

        @Override
        public List<Session> findActiveByAccount(UUID accountId, Instant activeAfter) {
            return byId.values().stream()
                    .filter(s -> s.accountId().equals(accountId) && s.isActive(activeAfter))
                    .toList();
        }

        @Override
        public List<Session> findByTokenFamilyId(UUID tokenFamilyId) {
            return byId.values().stream()
                    .filter(s -> s.tokenFamilyId().equals(tokenFamilyId))
                    .toList();
        }

        @Override
        public boolean rotate(
                UUID sessionId,
                byte[] expectedRefreshHash,
                byte[] nextRefreshHash,
                Instant rotatedAt,
                Instant nextExpiry) {
            Session current = byId.get(sessionId);
            if (current == null || !Arrays.equals(current.refreshTokenHash(), expectedRefreshHash)) {
                return false;
            }
            Session rotated = current.rotate(expectedRefreshHash, nextRefreshHash, rotatedAt, nextExpiry);
            byId.put(sessionId, rotated);
            return true;
        }

        @Override
        public boolean revoke(UUID sessionId, Instant revokedAt) {
            Session current = byId.get(sessionId);
            if (current == null) {
                return false;
            }
            byId.put(sessionId, current.revoke(revokedAt));
            return true;
        }

        @Override
        public int revokeFamily(UUID tokenFamilyId, Instant revokedAt) {
            familyRevoked = true;
            int n = 0;
            for (Session s : new ArrayList<>(byId.values())) {
                if (s.tokenFamilyId().equals(tokenFamilyId) && !s.isRevoked()) {
                    byId.put(s.id(), s.revoke(revokedAt));
                    n++;
                }
            }
            return n;
        }

        @Override
        public int revokeAllForAccount(UUID accountId, Instant revokedAt) {
            int n = 0;
            for (Session s : new ArrayList<>(byId.values())) {
                if (s.accountId().equals(accountId) && !s.isRevoked()) {
                    byId.put(s.id(), s.revoke(revokedAt));
                    n++;
                }
            }
            return n;
        }

        @Override
        public boolean markReuseDetected(UUID sessionId, Instant detectedAt) {
            Session current = byId.get(sessionId);
            if (current == null) {
                return false;
            }
            byId.put(sessionId, current.markReuseDetected(detectedAt));
            return true;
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
