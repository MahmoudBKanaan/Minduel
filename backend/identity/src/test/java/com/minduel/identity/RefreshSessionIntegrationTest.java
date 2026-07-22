package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.RefreshSessionCommand;
import com.minduel.identity.application.RefreshSessionResult;
import com.minduel.identity.application.RefreshSessionUseCase;
import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Refresh session integration: rotation race and family revocation on reuse. */
class RefreshSessionIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-07-20T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemorySessions sessions;
    private InMemoryDevices devices;
    private RefreshSessionUseCase useCase;
    private UUID accountId;
    private UUID deviceId;
    private UUID sessionId;
    private UUID familyId;
    private byte[] hashV1;

    @BeforeEach
    void setUp() {
        sessions = new InMemorySessions();
        devices = new InMemoryDevices();
        accountId = UUID.randomUUID();
        deviceId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
        familyId = UUID.randomUUID();
        hashV1 = sha("rt-v1");
        devices.register(new Device(
                deviceId, accountId, "Phone", "ANDROID", "1.0", "NORMAL", NOW, NOW, Optional.empty()));
        sessions.issue(Session.issue(
                sessionId, accountId, deviceId, familyId, hashV1, NOW.minusSeconds(30), NOW.plusSeconds(3600)));

        AtomicInteger n = new AtomicInteger(1);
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
                return "x";
            }
        };
        useCase = new RefreshSessionUseCase(
                sessions,
                devices,
                crypto,
                (a, s, now) -> {
                    int v = n.incrementAndGet();
                    return new SessionCredentialIssuer.IssuedCredentials(
                            "at-" + v, now.plusSeconds(900), "rt-v" + v, sha("rt-v" + v));
                },
                CLOCK);
    }

    @Test
    void rotationRaceOnlyOneWinner() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch gate = new CountDownLatch(1);
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> {
                gate.await(5, TimeUnit.SECONDS);
                try {
                    return useCase.refresh(
                            new RefreshSessionCommand("rt-v1", deviceId, "idempotency-key-90"),
                            new ActorContext(UUID.randomUUID(), Optional.empty(), "ip"));
                } catch (RuntimeException ex) {
                    return ex;
                }
            });
        }
        List<Future<Object>> futures = new ArrayList<>();
        for (Callable<Object> t : tasks) {
            futures.add(pool.submit(t));
        }
        gate.countDown();
        int successes = 0;
        int failures = 0;
        for (Future<Object> f : futures) {
            Object r = f.get(10, TimeUnit.SECONDS);
            if (r instanceof RefreshSessionResult) {
                successes++;
            } else {
                failures++;
            }
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        assertEquals(1, successes, "exactly one rotation should succeed");
        assertEquals(7, failures);
        Session stored = sessions.byId.get(sessionId);
        assertTrue(stored.previousHash().isPresent());
        assertTrue(Arrays.equals(hashV1, stored.previousHash().orElseThrow()));
    }

    @Test
    void reuseOfRotatedTokenRevokesFamily() {
        RefreshSessionResult first = useCase.refresh(
                new RefreshSessionCommand("rt-v1", deviceId, "idempotency-key-91"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "ip"));
        assertEquals(sessionId, first.sessionId());

        // Second session in same family (e.g. prior leaf) for family revoke coverage
        UUID siblingId = UUID.randomUUID();
        sessions.issue(Session.issue(
                siblingId,
                accountId,
                deviceId,
                familyId,
                sha("sibling"),
                NOW.minusSeconds(10),
                NOW.plusSeconds(3600)));

        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.refresh(
                        new RefreshSessionCommand("rt-v1", deviceId, "idempotency-key-92"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));

        assertTrue(sessions.byId.get(sessionId).isReuseDetected() || sessions.byId.get(sessionId).isRevoked());
        assertTrue(sessions.byId.get(siblingId).isRevoked() || sessions.familyRevoked);
        assertTrue(sessions.familyRevoked);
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
        volatile boolean familyRevoked;
        private final Object rotateLock = new Object();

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
            return List.of();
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
            synchronized (rotateLock) {
                Session current = byId.get(sessionId);
                if (current == null || !Arrays.equals(current.refreshTokenHash(), expectedRefreshHash)) {
                    return false;
                }
                byId.put(
                        sessionId,
                        current.rotate(expectedRefreshHash, nextRefreshHash, rotatedAt, nextExpiry));
                return true;
            }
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
            return 0;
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
            return List.of();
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
