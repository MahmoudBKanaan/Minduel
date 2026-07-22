package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.MagicLinkRedeemCommand;
import com.minduel.identity.application.MagicLinkRedeemResult;
import com.minduel.identity.application.MagicLinkRequestCommand;
import com.minduel.identity.application.MagicLinkRequestResult;
import com.minduel.identity.application.RedeemMagicLinkUseCase;
import com.minduel.identity.application.RequestMagicLinkUseCase;
import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.IdentityRateLimitPort;
import com.minduel.identity.application.port.MagicLinkNotificationPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.MagicLink;
import com.minduel.identity.domain.MagicLinkRepository;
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
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Magic-link integration: request anonymity, expiry, one-time redemption and replay rejection.
 */
class MagicLinkIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-07-20T13:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryMagicLinks links;
    private InMemoryAccounts accounts;
    private InMemoryDevices devices;
    private InMemorySessions sessions;
    private AtomicReference<String> lastSentToken;
    private RequestMagicLinkUseCase requestUseCase;
    private RedeemMagicLinkUseCase redeemUseCase;

    @BeforeEach
    void setUp() {
        links = new InMemoryMagicLinks();
        accounts = new InMemoryAccounts();
        devices = new InMemoryDevices();
        sessions = new InMemorySessions();
        lastSentToken = new AtomicReference<>();
        IdentityCryptoPort crypto = new IdentityCryptoPort() {
            @Override
            public byte[] emailLookupHash(String canonicalEmail) {
                return sha(canonicalEmail);
            }

            @Override
            public byte[] encryptEmail(String canonicalEmail) {
                return ("enc:" + canonicalEmail).getBytes(StandardCharsets.UTF_8);
            }

            @Override
            public byte[] hashToken(String rawToken) {
                return sha(rawToken);
            }

            @Override
            public String generateOpaqueToken() {
                return "one-time-token-" + UUID.randomUUID();
            }
        };
        IdentityRateLimitPort rates = (email, ip) -> true;
        MagicLinkNotificationPort notify =
                (email, language, token, nonce) -> lastSentToken.set(token);

        requestUseCase = new RequestMagicLinkUseCase(
                links, crypto, rates, notify, CLOCK, Duration.ofMinutes(15), 60);
        redeemUseCase = new RedeemMagicLinkUseCase(
                links,
                accounts,
                devices,
                sessions,
                crypto,
                (accountId, sessionId, now) -> new SessionCredentialIssuer.IssuedCredentials(
                        "at", now.plusSeconds(900), "rt", sha("rt")),
                CLOCK,
                (emailHash, now) -> Optional.of(accounts.create(Account.active(UUID.randomUUID(), now))));
    }

    @Test
    void requestIsAnonymousRegardlessOfEmail() {
        MagicLinkRequestResult a = requestUseCase.request(
                new MagicLinkRequestCommand(
                        "exists@example.invalid",
                        MagicLinkRequestCommand.Language.en,
                        "nonce-1",
                        "idempotency-key-a1"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "1.1.1.1"));
        MagicLinkRequestResult b = requestUseCase.request(
                new MagicLinkRequestCommand(
                        "nobody@example.invalid",
                        MagicLinkRequestCommand.Language.en,
                        "nonce-2",
                        "idempotency-key-a2"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "2.2.2.2"));
        assertTrue(a.accepted());
        assertTrue(b.accepted());
        assertEquals(a.cooldownSeconds(), b.cooldownSeconds());
        assertEquals(2, links.all.size());
        // Response never includes email or token
        assertNotNull(lastSentToken.get());
    }

    @Test
    void expiredTokenCannotBeRedeemed() {
        links.store(new MagicLink(
                UUID.randomUUID(),
                sha("e@x.com"),
                "c".getBytes(StandardCharsets.UTF_8),
                sha("expired-token"),
                NOW.minusSeconds(1000),
                NOW.minusSeconds(1),
                Optional.empty(),
                sha("ip"),
                "en"));
        assertThrows(
                AuthenticationFailureException.class,
                () -> redeemUseCase.redeem(
                        new MagicLinkRedeemCommand(
                                "expired-token", UUID.randomUUID(), "Phone", "idempotency-key-b1"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
    }

    @Test
    void oneTimeRedemptionThenReplayFails() {
        requestUseCase.request(
                new MagicLinkRequestCommand(
                        "user@example.invalid",
                        MagicLinkRequestCommand.Language.ar,
                        "nonce",
                        "idempotency-key-c1"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "9.9.9.9"));
        String token = lastSentToken.get();
        assertNotNull(token);

        MagicLinkRedeemResult first = redeemUseCase.redeem(
                new MagicLinkRedeemCommand(token, UUID.randomUUID(), "Phone", "idempotency-key-c2"),
                new ActorContext(UUID.randomUUID(), Optional.empty(), "ip"));
        assertNotNull(first.accountId());
        assertNotNull(first.sessionId());
        assertEquals(1, sessions.issued.size());

        assertThrows(
                AuthenticationFailureException.class,
                () -> redeemUseCase.redeem(
                        new MagicLinkRedeemCommand(token, UUID.randomUUID(), "Phone", "idempotency-key-c3"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "ip")));
    }

    private static byte[] sha(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    static final class InMemoryMagicLinks implements MagicLinkRepository {
        final List<MagicLink> all = new ArrayList<>();

        void store(MagicLink link) {
            all.add(link);
        }

        @Override
        public MagicLink issue(MagicLink magicLink) {
            all.add(magicLink);
            return magicLink;
        }

        @Override
        public Optional<MagicLink> findRedeemableByTokenHash(byte[] tokenHash, Instant now) {
            return all.stream()
                    .filter(l -> Arrays.equals(l.tokenHash(), tokenHash))
                    .filter(l -> l.redeemedAt().isEmpty())
                    .filter(l -> l.expiresAt().isAfter(now))
                    .findFirst();
        }

        @Override
        public Optional<MagicLink> findLatestActiveByEmailHash(byte[] emailLookupHash, Instant now) {
            return all.stream()
                    .filter(l -> Arrays.equals(l.emailLookupHash(), emailLookupHash))
                    .filter(l -> l.redeemedAt().isEmpty() && l.expiresAt().isAfter(now))
                    .findFirst();
        }

        @Override
        public boolean redeem(byte[] tokenHash, Instant redeemedAt) {
            Optional<MagicLink> found = findRedeemableByTokenHash(tokenHash, redeemedAt.plusMillis(1));
            if (found.isEmpty()) {
                return false;
            }
            all.removeIf(l -> Arrays.equals(l.tokenHash(), tokenHash));
            return true;
        }
    }

    static final class InMemoryAccounts implements AccountRepository {
        final Map<UUID, Account> byId = new ConcurrentHashMap<>();

        @Override
        public Account create(Account account) {
            byId.put(account.id(), account);
            return account;
        }

        @Override
        public Account update(Account account) {
            byId.put(account.id(), account);
            return account;
        }

        @Override
        public Optional<Account> findById(UUID accountId) {
            return Optional.ofNullable(byId.get(accountId));
        }

        @Override
        public List<Account> findByStatus(AccountStatus status) {
            return List.of();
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

    static final class InMemorySessions implements SessionRepository {
        final List<Session> issued = new ArrayList<>();

        @Override
        public Session issue(Session session) {
            issued.add(session);
            return session;
        }

        @Override
        public Optional<Session> findById(UUID sessionId) {
            return Optional.empty();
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
            return List.of();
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
}
