package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.AccountRestrictionListener;
import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.RefreshSessionCommand;
import com.minduel.identity.application.RefreshSessionUseCase;
import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.LiveEligibilityRevocationPort;
import com.minduel.identity.application.port.PresenceInvalidationPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import com.minduel.identity.infrastructure.token.AccessTokenService;
import com.minduel.identity.infrastructure.token.AccessTokenService.IssuedAccessToken;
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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ban and deletion invalidate access credentials, refresh, WebSocket presence, and queue/media
 * grants (KB identity lifecycle / live eligibility).
 */
class AccountRestrictionIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-07-21T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String REFRESH_RAW = "refresh-token-live-session-v1";

    private InMemorySessions sessions;
    private InMemoryDevices devices;
    private AccessTokenService accessTokens;
    private AccountRestrictionListener restrictionListener;
    private RefreshSessionUseCase refreshUseCase;

    private UUID accountId;
    private UUID deviceId;
    private UUID sessionId;
    private UUID familyId;
    private byte[] refreshHash;
    private IssuedAccessToken accessBefore;

    private final Set<UUID> queueAndMediaRevoked = ConcurrentHashMap.newKeySet();
    private final Set<String> websocketPresence = ConcurrentHashMap.newKeySet();
    private final AtomicInteger presenceInvalidations = new AtomicInteger();

    @BeforeEach
    void setUp() {
        sessions = new InMemorySessions();
        devices = new InMemoryDevices();
        accountId = UUID.randomUUID();
        deviceId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
        familyId = UUID.randomUUID();
        refreshHash = sha(REFRESH_RAW);

        devices.register(
                new Device(deviceId, accountId, "Phone", "ANDROID", "1.0", "NORMAL", NOW, NOW, Optional.empty()));
        sessions.issue(Session.issue(
                sessionId,
                accountId,
                deviceId,
                familyId,
                refreshHash,
                NOW.minusSeconds(60),
                NOW.plus(Duration.ofDays(30))));

        byte[] key = new byte[32];
        Arrays.fill(key, (byte) 7);
        accessTokens = new AccessTokenService(
                key,
                AccessTokenService.DEFAULT_ISSUER,
                AccessTokenService.DEFAULT_AUDIENCE,
                Duration.ofMinutes(10),
                CLOCK);
        accessBefore = accessTokens.issue(accountId, sessionId, NOW);

        // Model live WebSocket presence for the active session.
        websocketPresence.add(presenceKey(accountId, sessionId));

        LiveEligibilityRevocationPort live = id -> {
            queueAndMediaRevoked.add(id);
        };
        PresenceInvalidationPort presence = (a, s) -> {
            presenceInvalidations.incrementAndGet();
            websocketPresence.remove(presenceKey(a, s));
        };
        restrictionListener = new AccountRestrictionListener(sessions, live, presence, CLOCK);

        AtomicInteger n = new AtomicInteger();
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
                return "opaque";
            }
        };
        SessionCredentialIssuer credentials = (a, s, now) -> {
            int i = n.incrementAndGet();
            return new SessionCredentialIssuer.IssuedCredentials(
                    "at-" + i, now.plus(Duration.ofMinutes(10)), "rt-" + i, sha("rt-" + i));
        };
        refreshUseCase = new RefreshSessionUseCase(sessions, devices, crypto, credentials, CLOCK);
    }

    @Test
    void banInvalidatesAccessRefreshWebSocketQueueAndMediaGrants() {
        assertTrue(sessions.byId.get(sessionId).isActive(NOW));
        assertTrue(accessTokens.verify(accessBefore.token()).accountId().equals(accountId));
        assertTrue(websocketPresence.contains(presenceKey(accountId, sessionId)));
        assertFalse(queueAndMediaRevoked.contains(accountId));

        Account previous = Account.active(accountId, NOW.minusSeconds(1000));
        Account banned = previous.ban(NOW);
        var result = restrictionListener.onAccountStatusChanged(previous, banned);

        assertTrue(result.applied());
        assertEquals(1, result.sessionsRevoked());
        assertTrue(sessions.byId.get(sessionId).isRevoked());
        // Cryptographic verify still succeeds (stateless) but session store no longer allows refresh
        // or presence — callers must combine with session authority.
        assertTrue(accessTokens.verify(accessBefore.token()).accountId().equals(accountId));
        assertFalse(sessions.byId.get(sessionId).isActive(NOW));
        assertThrows(
                AuthenticationFailureException.class,
                () -> refreshUseCase.refresh(
                        new RefreshSessionCommand(REFRESH_RAW, deviceId, "idempotency-key-restrict-01"),
                        new ActorContext(UUID.randomUUID(), Optional.of(accountId), "203.0.113.20")));
        assertFalse(websocketPresence.contains(presenceKey(accountId, sessionId)));
        assertTrue(presenceInvalidations.get() >= 1);
        assertTrue(queueAndMediaRevoked.contains(accountId));
    }

    @Test
    void deletionPendingAndDeletedInvalidateSameLiveGrants() {
        for (boolean completeDeletion : List.of(false, true)) {
            setUp();
            Account previous = Account.active(accountId, NOW.minusSeconds(500));
            Account updated = completeDeletion
                    ? previous.requestDeletion(NOW).completeDeletion(NOW)
                    : previous.requestDeletion(NOW);

            var result = restrictionListener.onAccountStatusChanged(previous, updated);
            assertTrue(result.applied(), "restriction must apply for deletion path");
            assertTrue(sessions.byId.get(sessionId).isRevoked());
            assertFalse(sessions.byId.get(sessionId).isActive(NOW));
            assertThrows(
                    AuthenticationFailureException.class,
                    () -> refreshUseCase.refresh(
                            new RefreshSessionCommand(
                                    REFRESH_RAW, deviceId, "idempotency-key-restrict-del-" + completeDeletion),
                            new ActorContext(UUID.randomUUID(), Optional.of(accountId), "203.0.113.21")));
            assertFalse(websocketPresence.contains(presenceKey(accountId, sessionId)));
            assertTrue(queueAndMediaRevoked.contains(accountId));
        }
    }

    @Test
    void activeAccountKeepsRefreshAndLiveEligibility() {
        Account active = Account.active(accountId, NOW);
        var result = restrictionListener.onAccountStatusChanged(null, active);
        assertFalse(result.applied());
        assertTrue(sessions.byId.get(sessionId).isActive(NOW));
        assertTrue(websocketPresence.contains(presenceKey(accountId, sessionId)));
        assertFalse(queueAndMediaRevoked.contains(accountId));

        var refreshed = refreshUseCase.refresh(
                new RefreshSessionCommand(REFRESH_RAW, deviceId, "idempotency-key-restrict-ok-01"),
                new ActorContext(UUID.randomUUID(), Optional.of(accountId), "203.0.113.22"));
        assertFalse(refreshed.accessToken().isBlank());
        assertFalse(refreshed.refreshToken().isBlank());
    }

    private static String presenceKey(UUID accountId, UUID sessionId) {
        return accountId + "|" + sessionId;
    }

    private static byte[] sha(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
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
            return byId.values().stream()
                    .filter(s -> Arrays.equals(s.refreshTokenHash(), refreshTokenHash))
                    .findFirst();
        }

        @Override
        public Optional<Session> findByPreviousRefreshHash(byte[] previousRefreshHash) {
            return byId.values().stream()
                    .filter(s -> s.previousHash()
                            .map(h -> Arrays.equals(h, previousRefreshHash))
                            .orElse(false))
                    .findFirst();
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
            Session s = byId.get(sessionId);
            if (s == null || !Arrays.equals(s.refreshTokenHash(), expectedRefreshHash) || s.isRevoked()) {
                return false;
            }
            byId.put(sessionId, s.rotate(expectedRefreshHash, nextRefreshHash, rotatedAt, nextExpiry));
            return true;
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
            Session s = byId.get(sessionId);
            if (s == null) {
                return false;
            }
            byId.put(sessionId, s.markReuseDetected(detectedAt));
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
